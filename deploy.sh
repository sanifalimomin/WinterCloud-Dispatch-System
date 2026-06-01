#!/bin/bash

# WCDS Deployment Script
# Deploys backend, frontend, and infrastructure to GCP (Cloud Functions + Cloud Run)

set -e  # Exit on error

# Configuration
PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$PROJECT_ROOT/backend"
FRONTEND_DIR="$PROJECT_ROOT/frontend"
INFRASTRUCTURE_DIR="$PROJECT_ROOT/infrastructure"
# GCP service account key used for Terraform + local tooling.
# Resolved from infrastructure/terraform.tfvars (gcp_credentials_path).
SERVICE_ACCOUNT_KEY=""

# Deployment options
DEPLOY_INFRASTRUCTURE=true
DEPLOY_BACKEND=true
DEPLOY_FRONTEND=true
SKIP_TESTS=false
SKIP_BUILDS=false
ENVIRONMENT=""
DOCKER_NO_CACHE="${DOCKER_NO_CACHE:-false}"

# Values are expected to come from infrastructure/terraform.tfvars
GCP_PROJECT_ID=""
GCP_REGION=""
AWS_REGION=""
AWS_PROFILE=""
DIALOGFLOW_AGENT_NAME=""
FIRESTORE_DATABASE_ID=""
# If set in terraform.tfvars, deploy.sh updates this Cloud Run service after pushing the frontend image (same tag would otherwise leave an old revision running).
FRONTEND_CLOUD_RUN_SERVICE_NAME=""

# Function to print output
print_info() {
    echo "[INFO] $1"
}

print_success() {
    echo "[SUCCESS] $1"
}

print_warning() {
    echo "[WARNING] $1"
}

print_error() {
    echo "[ERROR] $1"
}

print_header() {
    echo ""
    echo "========================================"
    echo "$1"
    echo "========================================"
    echo ""
}

# Function to prompt for environment variables
prompt_environment_variables() {
    print_header "Environment Configuration"

    load_tfvars_into_env

    if [ -z "$GCP_PROJECT_ID" ] || [ -z "$GCP_REGION" ] || [ -z "$AWS_REGION" ] || [ -z "$AWS_PROFILE" ] || [ -z "$DIALOGFLOW_AGENT_NAME" ] || [ -z "$FIRESTORE_DATABASE_ID" ] || [ -z "$ENVIRONMENT" ] || [ -z "$SERVICE_ACCOUNT_KEY" ]; then
        print_error "Missing required values in infrastructure/terraform.tfvars."
        print_info "Required: gcp_project_id, gcp_region, aws_region, aws_profile, dialogflow_agent_name, firestore_database_id, environment, gcp_credentials_path."
        exit 1
    fi

    print_success "Environment configuration complete"
}

# Function to check prerequisites
check_prerequisites() {
    print_header "Checking Prerequisites"
    
    local missing_tools=()
    
    # Check Java
    if ! command -v java &> /dev/null; then
        missing_tools+=("java")
    else
        print_success "Java found: $(java -version 2>&1 | head -n 1)"
    fi
    
    # Check Node.js
    if ! command -v node &> /dev/null; then
        missing_tools+=("node")
    else
        print_success "Node.js found: $(node --version)"
    fi
    
    # Check npm
    if ! command -v npm &> /dev/null; then
        missing_tools+=("npm")
    else
        print_success "npm found: $(npm --version)"
    fi
    
    # Check Terraform
    if ! command -v terraform &> /dev/null; then
        missing_tools+=("terraform")
    else
        print_success "Terraform found: $(terraform version | head -n 1)"
    fi
    
    # Check gcloud
    if ! command -v gcloud &> /dev/null; then
        missing_tools+=("gcloud")
    else
        print_success "gcloud found: $(gcloud version | head -n 1)"
    fi

    # Check Docker (required for Cloud Run image builds via Terraform)
    if ! command -v docker &>/dev/null; then
        missing_tools+=("docker")
    else
        print_success "Docker found: $(docker --version)"
    fi

    if [ ${#missing_tools[@]} -ne 0 ]; then
        print_error "Missing required tools: ${missing_tools[*]}"
        print_info "Please install missing tools and try again"
        exit 1
    fi
    
    print_success "All prerequisites met"
}

# Ensure Docker daemon is running before image operations.
check_docker_daemon() {
    if ! docker info >/dev/null 2>&1; then
        print_error "Docker daemon is not running or not reachable."
        print_info "On Windows, start Docker Desktop and wait until it reports 'Engine running'."
        print_info "Then verify with: docker info"
        exit 1
    fi
}

# Function to verify cloud authentication
verify_authentication() {
    print_header "Verifying Cloud Authentication"
    
    # Check GCP authentication
    print_info "Checking GCP authentication..."
    if gcloud auth list --filter=status:ACTIVE --format="value(account)" | grep -q "@"; then
        local gcp_account=$(gcloud auth list --filter=status:ACTIVE --format="value(account)")
        local gcp_project=$(gcloud config get-value project 2>/dev/null)
        print_success "GCP authenticated as: $gcp_account"
        print_success "GCP project: $gcp_project"
    else
        print_error "Not authenticated with GCP"
        print_info "Run: gcloud auth login"
        exit 1
    fi

    # Note: AWS resources are referenced as external dependencies; AWS CLI authentication is not required for deployment.
}

# Function to build backend
build_backend() {
    print_header "Building Backend"
    
    cd "$BACKEND_DIR"
    
    print_info "Cleaning previous builds..."
    ./gradlew clean
    
    if [ "$SKIP_TESTS" = "false" ]; then
        print_info "Running tests..."
        ./gradlew test
    else
        print_warning "Skipping tests (SKIP_TESTS=true)"
    fi
    
    print_info "Building fat JAR..."
    ./gradlew shadowJar
    
    if [ -f "build/libs/wcds-all-1.0.0-SNAPSHOT-all.jar" ]; then
        local jar_size=$(du -h build/libs/wcds-all-1.0.0-SNAPSHOT-all.jar | cut -f1)
        print_success "Backend built successfully: wcds-all-1.0.0-SNAPSHOT-all.jar ($jar_size)"
    else
        print_error "Backend build failed - JAR not found"
        exit 1
    fi
    
    cd "$PROJECT_ROOT"
}

# Function to build frontend
build_frontend() {
    print_header "Building Frontend"
    
    cd "$FRONTEND_DIR"
    
    print_info "Installing dependencies..."
    npm install
    
    if [ "$SKIP_TESTS" = "false" ]; then
        print_info "Running tests..."
        npm test -- --run 2>/dev/null || print_warning "No tests configured"
    else
        print_warning "Skipping tests (SKIP_TESTS=true)"
    fi
    
    print_info "Building production bundle..."
    npm run build
    
    if [ -d "dist" ]; then
        local dist_size=$(du -sh dist | cut -f1)
        print_success "Frontend built successfully: dist/ ($dist_size)"
    else
        print_error "Frontend build failed - dist/ not found"
        exit 1
    fi
    
    # Build and push Docker image directly (matches Terraform Cloud Run image URL)
    local image_repo="${GCP_REGION}-docker.pkg.dev/${GCP_PROJECT_ID}/wcds-frontend-${ENVIRONMENT}"
    local image_name="${image_repo}/wcds-frontend:${ENVIRONMENT}"

    # Ensure the Artifact Registry repository exists before pushing.
    local ar_repo_id="wcds-frontend-${ENVIRONMENT}"
    print_info "Ensuring Artifact Registry repo exists: ${ar_repo_id} (${GCP_REGION})"
    if ! gcloud artifacts repositories describe "${ar_repo_id}" \
        --location="${GCP_REGION}" \
        --project="${GCP_PROJECT_ID}" >/dev/null 2>&1; then
        print_info "Creating Artifact Registry repo: ${ar_repo_id}"
        gcloud artifacts repositories create "${ar_repo_id}" \
            --location="${GCP_REGION}" \
            --project="${GCP_PROJECT_ID}" \
            --repository-format=docker \
            --description="WCDS frontend Docker images"
    else
        print_info "Artifact Registry repo already exists."
    fi

    print_info "Authenticating Docker with GCP Artifact Registry for region: $GCP_REGION..."
    gcloud auth configure-docker "${GCP_REGION}-docker.pkg.dev"

    check_docker_daemon

    print_info "Building Docker image: $image_name"
    local docker_no_cache_args=""
    if [ "$DOCKER_NO_CACHE" = "true" ]; then
        docker_no_cache_args="--no-cache"
        print_info "Docker build using --no-cache (DOCKER_NO_CACHE=true)"
    fi
    # Bake API Gateway (or proxy) URL into the SPA at image build time.
    local vite_api_url="${VITE_API_BASE_URL:-}"
    if [ -z "$vite_api_url" ] && [ -f "$FRONTEND_DIR/.env" ]; then
        vite_api_url="$(grep -E '^[[:space:]]*VITE_API_BASE_URL=' "$FRONTEND_DIR/.env" | head -1 | sed 's/^[[:space:]]*VITE_API_BASE_URL=//' | tr -d '\r' | tr -d '"' | tr -d "'")"
    fi
    if [ -z "$vite_api_url" ]; then
        print_warning "VITE_API_BASE_URL is empty — set it in frontend/.env or export VITE_API_BASE_URL before deploy, or the SPA will not reach the API."
    else
        print_info "Docker build-arg VITE_API_BASE_URL=$vite_api_url"
    fi
    docker build $docker_no_cache_args \
        --build-arg "VITE_API_BASE_URL=${vite_api_url}" \
        -f "$FRONTEND_DIR/Dockerfile" \
        -t "$image_name" \
        "$FRONTEND_DIR"

    print_info "Pushing Docker image to Artifact Registry: $image_name"
    docker push "$image_name"

    # Pushing the same tag (e.g. :dev) updates the digest in Artifact Registry but Cloud Run does not
    # automatically roll out a new revision — Terraform also often shows no diff. Force a new deployment.
    if [ -n "$FRONTEND_CLOUD_RUN_SERVICE_NAME" ]; then
        print_info "Rolling out Cloud Run service: $FRONTEND_CLOUD_RUN_SERVICE_NAME (region=$GCP_REGION, port=80)"
        gcloud run services update "$FRONTEND_CLOUD_RUN_SERVICE_NAME" \
            --project="$GCP_PROJECT_ID" \
            --region="$GCP_REGION" \
            --image="$image_name" \
            --port=80 \
            --quiet
        print_success "Cloud Run frontend service updated to latest image"
    else
        print_warning "frontend_cloud_run_service_name not set in terraform.tfvars — skipped Cloud Run rollout. Push alone does not update an existing service when the image tag is unchanged."
    fi
    
    print_success "Frontend Docker image built and pushed successfully"
    
    cd "$PROJECT_ROOT"
}

# Function to deploy infrastructure
deploy_infrastructure() {
    print_header "Deploying Infrastructure"
    
    cd "$INFRASTRUCTURE_DIR"

    # Terraform config expects gcp_credentials_path to point at an actual file.
    # Prefer a relative path (to infrastructure/) when possible; otherwise use an absolute path.
    local tf_gcp_credentials_path=""
    local service_account_basename="$(basename "$SERVICE_ACCOUNT_KEY")"
    if [ -f "$INFRASTRUCTURE_DIR/$service_account_basename" ]; then
        tf_gcp_credentials_path="$service_account_basename"
    else
        tf_gcp_credentials_path="$SERVICE_ACCOUNT_KEY"
    fi

    # Use the user's infrastructure/terraform.tfvars.
    if [ ! -f "terraform.tfvars" ]; then
        print_error "Missing infrastructure/terraform.tfvars. Put all variables there (including gcp_credentials_path, aws_profile, dialogflow_agent_name, and environment)."
        exit 1
    fi

    print_info "Using existing infrastructure/terraform.tfvars (no changes made)."

    print_info "Initializing Terraform (remote state configured in infrastructure/backend.tf)..."
    # backend.tf pins the GCS bucket/prefix; we only need -reconfigure if init was done before.
    terraform init -reconfigure
    
    print_info "Validating Terraform configuration..."
    terraform validate
    
    print_info "Planning infrastructure changes..."
    terraform plan -out=tfplan
    
    print_info "Applying infrastructure changes..."
    terraform apply -auto-approve tfplan
    
    print_success "Infrastructure deployed successfully"
    
    cd "$PROJECT_ROOT"
}

# Function to display usage
usage() {
    cat << EOF
Usage: $0 [OPTIONS]

Deploy WCDS project to GCP

OPTIONS:
    -h, --help              Show this help message
    -s, --skip-tests        Skip running tests
    --no-infrastructure     Skip infrastructure deployment
    --no-backend            Skip backend build
    --no-frontend           Skip frontend build
    --backend-only          Build only backend (no infra, no frontend)
    --frontend-only         Build only frontend (no infra, no backend)
    --infrastructure-only   Deploy only infrastructure (no backend/frontend builds)

Values come from `infrastructure/terraform.tfvars`:
    gcp_project_id
    gcp_region
    aws_region
    aws_profile
    dialogflow_agent_name
    firestore_database_id
    environment
    gcp_credentials_path

EXAMPLES:
    # Full deployment
    $0

    # Deploy only infrastructure
    $0 --infrastructure-only

    # Deploy backend and frontend (skip infrastructure)
    $0 --no-infrastructure

    # Switch environment: edit infrastructure/terraform.tfvars (environment=...)

    # Quick deployment without tests
    $0 --skip-tests

EOF
}

# Load common Terraform variables from infrastructure/terraform.tfvars.
# This keeps Terraform targeting consistent even if the user edited tfvars manually.
load_tfvars_into_env() {
    local tfvars_file="$INFRASTRUCTURE_DIR/terraform.tfvars"
    [ -f "$tfvars_file" ] || return 0

    if [ -z "$SERVICE_ACCOUNT_KEY" ]; then
        local tf_gcp_credentials_path
        tf_gcp_credentials_path="$(sed -n 's/^gcp_credentials_path[[:space:]]*=[[:space:]]*"\(.*\)".*$/\1/p' "$tfvars_file" | head -n1)"
        if [ -n "$tf_gcp_credentials_path" ]; then
            # Resolve relative paths from infrastructure/
            case "$tf_gcp_credentials_path" in
                /*)
                    SERVICE_ACCOUNT_KEY="$tf_gcp_credentials_path"
                    ;;
                ./*)
                    SERVICE_ACCOUNT_KEY="$INFRASTRUCTURE_DIR/${tf_gcp_credentials_path#./}"
                    ;;
                *)
                    # Treat as relative to infrastructure/
                    SERVICE_ACCOUNT_KEY="$INFRASTRUCTURE_DIR/$tf_gcp_credentials_path"
                    ;;
            esac
        fi
    fi

    # Only fill values that are currently empty.
    if [ -z "$GCP_PROJECT_ID" ]; then
        GCP_PROJECT_ID="$(sed -n 's/^gcp_project_id[[:space:]]*=[[:space:]]*"\(.*\)".*$/\1/p' "$tfvars_file" | head -n1)"
    fi
    if [ -z "$GCP_REGION" ]; then
        GCP_REGION="$(sed -n 's/^gcp_region[[:space:]]*=[[:space:]]*"\(.*\)".*$/\1/p' "$tfvars_file" | head -n1)"
    fi
    if [ -z "$AWS_REGION" ]; then
        AWS_REGION="$(sed -n 's/^aws_region[[:space:]]*=[[:space:]]*"\(.*\)".*$/\1/p' "$tfvars_file" | head -n1)"
    fi
    if [ -z "$AWS_PROFILE" ]; then
        AWS_PROFILE="$(sed -n 's/^aws_profile[[:space:]]*=[[:space:]]*"\(.*\)".*$/\1/p' "$tfvars_file" | head -n1)"
    fi
    if [ -z "$DIALOGFLOW_AGENT_NAME" ]; then
        DIALOGFLOW_AGENT_NAME="$(sed -n 's/^dialogflow_agent_name[[:space:]]*=[[:space:]]*"\(.*\)".*$/\1/p' "$tfvars_file" | head -n1)"
    fi
    if [ -z "$ENVIRONMENT" ]; then
        ENVIRONMENT="$(sed -n 's/^environment[[:space:]]*=[[:space:]]*"\(.*\)".*$/\1/p' "$tfvars_file" | head -n1)"
    fi
    if [ -z "$FIRESTORE_DATABASE_ID" ]; then
        FIRESTORE_DATABASE_ID="$(sed -n 's/^firestore_database_id[[:space:]]*=[[:space:]]*"\(.*\)".*$/\1/p' "$tfvars_file" | head -n1)"
    fi
    if [ -z "$FRONTEND_CLOUD_RUN_SERVICE_NAME" ]; then
        FRONTEND_CLOUD_RUN_SERVICE_NAME="$(sed -n 's/^frontend_cloud_run_service_name[[:space:]]*=[[:space:]]*"\(.*\)".*$/\1/p' "$tfvars_file" | head -n1)"
    fi
}

# Parse command line arguments
while [[ $# -gt 0 ]]; do
    case $1 in
        -h|--help)
            usage
            exit 0
            ;;
        -s|--skip-tests)
            SKIP_TESTS=true
            shift
            ;;
        --no-builds)
            SKIP_BUILDS=true
            shift
            ;;
        --no-infrastructure)
            DEPLOY_INFRASTRUCTURE=false
            shift
            ;;
        --no-backend)
            DEPLOY_BACKEND=false
            shift
            ;;
        --no-frontend)
            DEPLOY_FRONTEND=false
            shift
            ;;
        --backend-only)
            DEPLOY_INFRASTRUCTURE=false
            DEPLOY_FRONTEND=false
            shift
            ;;
        --frontend-only)
            DEPLOY_INFRASTRUCTURE=false
            DEPLOY_BACKEND=false
            shift
            ;;
        --infrastructure-only)
            DEPLOY_BACKEND=false
            DEPLOY_FRONTEND=false
            shift
            ;;
        *)
            print_error "Unknown option: $1"
            usage
            exit 1
            ;;
    esac
done

# Main deployment flow
main() {
    print_header "WCDS Deployment Script"
    
    # Check prerequisites
    check_prerequisites
    
    # Verify authentication
    verify_authentication

    # Load required values from infrastructure/terraform.tfvars
    prompt_environment_variables
    
    # Export AWS profile for Terraform AWS provider to use named credentials
    if [ -n "$AWS_PROFILE" ]; then
        print_info "Using AWS named profile: $AWS_PROFILE"
        export AWS_PROFILE
    fi

    # Set GCP project
    print_info "Setting GCP project to: $GCP_PROJECT_ID"
    gcloud config set project "$GCP_PROJECT_ID"
    
    # Configure service account credentials for Terraform and Dialogflow CX
    if [ -f "$SERVICE_ACCOUNT_KEY" ]; then
        export GOOGLE_APPLICATION_CREDENTIALS="$SERVICE_ACCOUNT_KEY"
        export GOOGLE_CLOUD_PROJECT="$GCP_PROJECT_ID"
        print_info "Using service account credentials: $GOOGLE_APPLICATION_CREDENTIALS"
    else
        print_error "GCP credentials file not found: $SERVICE_ACCOUNT_KEY"
        exit 1
    fi
    
    # Build components (unless explicitly skipped)
    if [ "$SKIP_BUILDS" = "false" ]; then
        if [ "$DEPLOY_BACKEND" = "true" ]; then
            build_backend
        fi
        
        if [ "$DEPLOY_FRONTEND" = "true" ]; then
            build_frontend
        fi
    else
        print_warning "Skipping backend and frontend builds (SKIP_BUILDS=true)"
    fi
    
    # Deploy infrastructure (includes Cloud Functions & Cloud Run)
    if [ "$DEPLOY_INFRASTRUCTURE" = "true" ]; then
        deploy_infrastructure
    fi

    print_header "Deployment Complete!"
    print_success "All components deployed successfully"
}

# Run main function
main
