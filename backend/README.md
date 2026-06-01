# WCDS Backend

Java 17 backend implementation for the WinterCloud Dispatch System.

## Structure

```
backend/
├── src/main/java/com/wintersoft/wcds/
│   ├── model/              # Domain models (User, Service, Booking, etc.)
│   └── chatbot/            # Module 2: Virtual Assistant
│       ├── DialogflowWebhook.java
│       ├── handler/        # Intent handlers
│       ├── model/          # Dialogflow models
│       └── service/        # Business logic
├── config/
│   └── dialogflow-agent/   # Dialogflow CX configuration
├── build.gradle            # Gradle build configuration
├── settings.gradle         # Gradle settings
└── gradle.properties       # Java version and encoding

```

## Technology Stack

- **Language**: Java 17
- **Build Tool**: Gradle 8.x with Shadow plugin
- **Cloud Platform**: GCP (Cloud Functions, Firestore, Pub/Sub, Dialogflow CX)
- **Cross-Cloud**: AWS SDK for DynamoDB access
- **Testing**: JUnit 5

## Build

Build the project:
```bash
./gradlew build
```

Create fat JAR for deployment:
```bash
./gradlew shadowJar
```

The output will be in `build/libs/wcds-all.jar`

## Modules

### Module 2: Virtual Assistant (Chatbot)
- **Location**: `src/main/java/com/wintersoft/wcds/chatbot/`
- **Service**: GCP Dialogflow CX
- **Deployment**: Cloud Functions
- **Features**:
  - Navigation help
  - Service lookup
  - Booking lookup
  - Concern submission

### Shared Models
- **Location**: `src/main/java/com/wintersoft/wcds/model/`
- **Models**: User, Service, Booking, IssueTicket, Message

## Dependencies

Key dependencies (see `build.gradle` for complete list):
- `com.google.cloud:google-cloud-dialogflow-cx` - Dialogflow integration
- `com.google.cloud:google-cloud-firestore` - Session storage
- `com.google.cloud:google-cloud-pubsub` - Message passing
- `software.amazon.awssdk:dynamodb` - AWS DynamoDB access
- `com.google.code.gson:gson` - JSON processing

## Configuration

### Dialogflow Agent
Configuration files are in `config/dialogflow-agent/`:
- `agent.json` - Agent settings
- `intents/` - Intent definitions
- `entity-types/` - Custom entities

### Environment Variables
Required for Cloud Functions deployment:
- `GCP_PROJECT_ID` - GCP project ID
- `AWS_REGION` - AWS region for DynamoDB
- `AWS_ACCESS_KEY_ID` - AWS credentials
- `AWS_SECRET_ACCESS_KEY` - AWS credentials
- `DYNAMODB_TABLE_PREFIX` - Table name prefix

## Deployment

Deploy to GCP Cloud Functions using Terraform (see `../infrastructure/`):

```bash
cd ../infrastructure
terraform init
terraform apply
```

Or deploy manually:
```bash
gcloud functions deploy dialogflow-webhook \
  --gen2 \
  --runtime=java17 \
  --region=us-central1 \
  --source=. \
  --entry-point=com.wintersoft.wcds.chatbot.DialogflowWebhook \
  --trigger-http \
  --allow-unauthenticated
```

## Testing

Run tests:
```bash
./gradlew test
```

Run specific test:
```bash
./gradlew test --tests "com.wintersoft.wcds.chatbot.*"
```

## Development

### Local Development
1. Set environment variables
2. Run Gradle build
3. Test locally with Cloud Functions Framework

### Code Style
- Follow Java naming conventions
- Use Java 17 features (records, text blocks, pattern matching)
- Add JavaDoc for public APIs
- Keep methods focused and small

## Cross-Cloud Integration

The backend integrates with AWS services:
- **DynamoDB**: Service and booking data storage
- **SNS**: Notification publishing
- **Cognito**: User authentication (frontend integration)

Access is via AWS SDK with credentials configured in environment variables.

## Future Modules

- Module 3: Message Passing (to be migrated from Python)
- Module 4: Notifications
- Module 5: Analytics

## Troubleshooting

### Build Issues
```bash
# Clean build
./gradlew clean build

# Refresh dependencies
./gradlew build --refresh-dependencies
```

### Deployment Issues
- Verify GCP credentials: `gcloud auth list`
- Check Cloud Function logs: `gcloud functions logs read dialogflow-webhook`
- Verify environment variables are set

### Common Errors
- **ClassNotFoundException**: Ensure Shadow plugin is creating fat JAR
- **Authentication errors**: Check AWS/GCP credentials
- **Firestore errors**: Verify Firestore is enabled in GCP project
