resource "aws_dynamodb_table" "users" {
  name         = "WCDS_Users"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "userId"

  attribute {
    name = "userId"
    type = "S"
  }

  attribute {
    name = "email"
    type = "S"
  }

  global_secondary_index {
    name            = "email-index"
    hash_key        = "email"
    projection_type = "ALL"
  }

  tags = { Environment = var.environment, Module = "auth" }
}

resource "aws_dynamodb_table" "security_questions" {
  name         = "WCDS_SecurityQuestions"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "userId"

  attribute {
    name = "userId"
    type = "S"
  }

  tags = { Environment = var.environment, Module = "auth" }
}

resource "aws_dynamodb_table" "caesar_cipher" {
  name         = "WCDS_CaesarCipher"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "userId"
  range_key    = "sessionId"

  attribute {
    name = "userId"
    type = "S"
  }

  attribute {
    name = "sessionId"
    type = "S"
  }

  ttl {
    attribute_name = "expiryTimestamp"
    enabled        = true
  }

  tags = { Environment = var.environment, Module = "auth" }
}

resource "aws_dynamodb_table" "auth_log" {
  name         = "WCDS_AuthLog"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "userId"
  range_key    = "timestamp"

  attribute {
    name = "userId"
    type = "S"
  }

  attribute {
    name = "timestamp"
    type = "S"
  }

  tags = { Environment = var.environment, Module = "auth" }
}

resource "aws_cognito_user_pool" "wcds_pool" {
  name = "WCDS-UserPool-${var.environment}"

  password_policy {
    minimum_length    = 8
    require_uppercase = true
    require_lowercase = true
    require_numbers   = true
    require_symbols   = true
  }

  username_attributes      = ["email"]
  auto_verified_attributes = ["email"]

  account_recovery_setting {
    recovery_mechanism {
      name     = "verified_email"
      priority = 1
    }
  }

  schema {
    name                = "email"
    attribute_data_type = "String"
    required            = true
    mutable             = true
  }

  schema {
    name                = "given_name"
    attribute_data_type = "String"
    required            = false
    mutable             = true
  }

  schema {
    name                = "family_name"
    attribute_data_type = "String"
    required            = false
    mutable             = true
  }

  schema {
    name                     = "userType"
    attribute_data_type      = "String"
    required                 = false
    mutable                  = true
    string_attribute_constraints {
      min_length = 0
      max_length = 20
    }
  }
  
  lifecycle {
      ignore_changes = [schema]
  }
  
  tags = { Environment = var.environment, Module = "auth" }
}

resource "aws_cognito_user_pool_client" "wcds_client" {
  name         = "WCDS-WebClient-${var.environment}"
  user_pool_id = aws_cognito_user_pool.wcds_pool.id

  generate_secret = false

  explicit_auth_flows = [
    "ALLOW_USER_PASSWORD_AUTH",
    "ALLOW_REFRESH_TOKEN_AUTH",
    "ALLOW_USER_SRP_AUTH",
  ]
}

resource "aws_iam_role" "lambda_role" {
  name = "wcds-auth-lambda-role-${var.environment}"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Principal = {
        Service = "lambda.amazonaws.com"
      }
      Action = "sts:AssumeRole"
    }]
  })

  tags = {
    Environment = var.environment
    Module      = "auth"
  }
}

resource "aws_iam_role_policy_attachment" "lambda_basic_execution" {
  role       = aws_iam_role.lambda_role.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSLambdaBasicExecutionRole"
}

resource "aws_iam_role_policy_attachment" "lambda_dynamodb_access" {
  role       = aws_iam_role.lambda_role.name
  policy_arn = "arn:aws:iam::aws:policy/AmazonDynamoDBFullAccess"
}

resource "aws_iam_role_policy_attachment" "lambda_cognito_access" {
  role       = aws_iam_role.lambda_role.name
  policy_arn = "arn:aws:iam::aws:policy/AmazonCognitoPowerUser"
}

resource "aws_iam_role_policy" "lambda_ses" {
  name = "wcds-auth-lambda-ses-${var.environment}"
  role = aws_iam_role.lambda_role.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Action = [
        "ses:VerifyEmailIdentity",
        "ses:SendEmail",
        "ses:SendRawEmail",
      ]
      Resource = "*"
    }]
  })
}

data "archive_file" "register_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_register.zip"
  source_dir  = "${path.root}/functions/auth/fn_register"
}

resource "aws_lambda_function" "register" {
  function_name    = "WCDS_Register-${var.environment}"
  filename         = data.archive_file.register_zip.output_path
  source_code_hash = data.archive_file.register_zip.output_base64sha256
  runtime          = "python3.11"
  handler          = "lambda_function.lambda_handler"
  role             = aws_iam_role.lambda_role.arn
  timeout          = 15

  environment {
    variables = {
      COGNITO_USER_POOL_ID = aws_cognito_user_pool.wcds_pool.id
      SES_SENDER_EMAIL     = var.ses_sender_email
    }
  }

  tags = { Environment = var.environment, Module = "auth" }
}

data "archive_file" "login_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_login.zip"
  source_dir  = "${path.root}/functions/auth/fn_login"
}

resource "aws_lambda_function" "login" {
  function_name    = "WCDS_Login-${var.environment}"
  filename         = data.archive_file.login_zip.output_path
  source_code_hash = data.archive_file.login_zip.output_base64sha256
  runtime          = "python3.11"
  handler          = "lambda_function.lambda_handler"
  role             = aws_iam_role.lambda_role.arn
  timeout          = 15

  environment {
    variables = {
      COGNITO_CLIENT_ID = aws_cognito_user_pool_client.wcds_client.id
    }
  }

  tags = { Environment = var.environment, Module = "auth" }
}

data "archive_file" "security_check_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_security_check.zip"
  source_dir  = "${path.root}/functions/auth/fn_security_check"
}

resource "aws_lambda_function" "security_check" {
  function_name    = "WCDS_SecurityCheck-${var.environment}"
  filename         = data.archive_file.security_check_zip.output_path
  source_code_hash = data.archive_file.security_check_zip.output_base64sha256
  runtime          = "python3.11"
  handler          = "lambda_function.lambda_handler"
  role             = aws_iam_role.lambda_role.arn
  timeout          = 10

  tags = { Environment = var.environment, Module = "auth" }
}

resource "aws_apigatewayv2_api" "auth_api" {
  name          = "WCDS-Auth-API-${var.environment}"
  protocol_type = "HTTP"

  cors_configuration {
    allow_origins = ["*"]
    allow_methods = ["GET", "POST", "PATCH", "DELETE", "OPTIONS"]
    allow_headers = ["Content-Type", "Authorization", "x-api-key"]
    max_age       = 86400
  }

  tags = { Environment = var.environment, Module = "auth" }
}

resource "aws_apigatewayv2_stage" "auth_stage" {
  api_id      = aws_apigatewayv2_api.auth_api.id
  name        = "$default"
  auto_deploy = true
}

resource "aws_apigatewayv2_integration" "register_integration" {
  api_id                 = aws_apigatewayv2_api.auth_api.id
  integration_type       = "AWS_PROXY"
  integration_uri        = aws_lambda_function.register.invoke_arn
  payload_format_version = "2.0"
}

resource "aws_apigatewayv2_integration" "login_integration" {
  api_id                 = aws_apigatewayv2_api.auth_api.id
  integration_type       = "AWS_PROXY"
  integration_uri        = aws_lambda_function.login.invoke_arn
  payload_format_version = "2.0"
}

resource "aws_apigatewayv2_integration" "security_check_integration" {
  api_id                 = aws_apigatewayv2_api.auth_api.id
  integration_type       = "AWS_PROXY"
  integration_uri        = aws_lambda_function.security_check.invoke_arn
  payload_format_version = "2.0"
}

resource "aws_apigatewayv2_route" "register_route" {
  api_id    = aws_apigatewayv2_api.auth_api.id
  route_key = "POST /auth/register"
  target    = "integrations/${aws_apigatewayv2_integration.register_integration.id}"
}

resource "aws_apigatewayv2_route" "login_route" {
  api_id    = aws_apigatewayv2_api.auth_api.id
  route_key = "POST /auth/login"
  target    = "integrations/${aws_apigatewayv2_integration.login_integration.id}"
}

resource "aws_apigatewayv2_route" "security_check_route" {
  api_id    = aws_apigatewayv2_api.auth_api.id
  route_key = "POST /auth/security_check"
  target    = "integrations/${aws_apigatewayv2_integration.security_check_integration.id}"
}

resource "aws_lambda_permission" "register_permission" {
  statement_id  = "AllowAPIGatewayInvoke"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.register.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.auth_api.execution_arn}/*/*"
}

resource "aws_lambda_permission" "login_permission" {
  statement_id  = "AllowAPIGatewayInvoke"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.login.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.auth_api.execution_arn}/*/*"
}

resource "aws_lambda_permission" "security_check_permission" {
  statement_id  = "AllowAPIGatewayInvoke"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.security_check.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.auth_api.execution_arn}/*/*"
}
