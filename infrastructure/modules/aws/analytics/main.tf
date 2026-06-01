resource "aws_dynamodb_table" "feedback" {
  name         = "wcds-${var.environment}-feedback"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "feedbackId"

  attribute {
    name = "feedbackId"
    type = "S"
  }

  attribute {
    name = "serviceType"
    type = "S"
  }

  global_secondary_index {
    name            = "serviceType-index"
    hash_key        = "serviceType"
    projection_type = "ALL"
  }

  tags = {
    Environment = var.environment
    Module      = "analytics"
  }
}

resource "aws_dynamodb_table" "user_stats" {
  name         = "wcds-${var.environment}-user-stats"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "userId"

  attribute {
    name = "userId"
    type = "S"
  }

  tags = {
    Environment = var.environment
    Module      = "analytics"
  }
}

resource "aws_iam_role" "lambda_role" {
  name = "wcds-analytics-lambda-role-${var.environment}"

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
    Module      = "analytics"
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

resource "aws_iam_role_policy_attachment" "lambda_comprehend_access" {
  role       = aws_iam_role.lambda_role.name
  policy_arn = "arn:aws:iam::aws:policy/ComprehendReadOnly"
}

resource "aws_iam_role_policy" "lambda_invoke_notifications" {
  name = "wcds-analytics-notify-${var.environment}"
  role = aws_iam_role.lambda_role.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["execute-api:Invoke"]
      Resource = "*"
    }]
  })
}

data "archive_file" "submit_feedback_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_submit_feedback.zip"
  source_dir  = "${path.root}/../infrastructure/functions/analytics/fn_submit_feedback"
}

resource "aws_lambda_function" "submit_feedback" {
  function_name    = "wcds-${var.environment}-submit-feedback"
  filename         = data.archive_file.submit_feedback_zip.output_path
  source_code_hash = data.archive_file.submit_feedback_zip.output_base64sha256
  runtime          = "python3.11"
  handler          = "lambda_function.lambda_handler"
  role             = aws_iam_role.lambda_role.arn
  timeout          = 30

  environment {
    variables = {
      AWS_REGION_NAME          = var.aws_region
      FEEDBACK_TABLE_NAME      = aws_dynamodb_table.feedback.name
      WCDS_API_KEY             = var.wcds_api_key
      NOTIFICATION_TRIGGER_URL = var.notification_trigger_url
    }
  }

  tags = {
    Environment = var.environment
    Module      = "analytics"
  }
}

data "archive_file" "get_feedback_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_get_feedback.zip"
  source_dir  = "${path.root}/../infrastructure/functions/analytics/fn_get_feedback"
}

resource "aws_lambda_function" "get_feedback" {
  function_name    = "wcds-${var.environment}-get-feedback"
  filename         = data.archive_file.get_feedback_zip.output_path
  source_code_hash = data.archive_file.get_feedback_zip.output_base64sha256
  runtime          = "python3.11"
  handler          = "lambda_function.lambda_handler"
  role             = aws_iam_role.lambda_role.arn
  timeout          = 30

  environment {
    variables = {
      FEEDBACK_TABLE_NAME = aws_dynamodb_table.feedback.name
      WCDS_API_KEY        = var.wcds_api_key
    }
  }

  tags = {
    Environment = var.environment
    Module      = "analytics"
  }
}

data "archive_file" "get_statistics_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_get_statistics.zip"
  source_dir  = "${path.root}/../infrastructure/functions/analytics/fn_get_statistics"
}

resource "aws_lambda_function" "get_statistics" {
  function_name    = "wcds-${var.environment}-get-statistics"
  filename         = data.archive_file.get_statistics_zip.output_path
  source_code_hash = data.archive_file.get_statistics_zip.output_base64sha256
  runtime          = "python3.11"
  handler          = "lambda_function.lambda_handler"
  role             = aws_iam_role.lambda_role.arn
  timeout          = 30

  environment {
    variables = {
      FEEDBACK_TABLE_NAME   = aws_dynamodb_table.feedback.name
      USER_STATS_TABLE_NAME = aws_dynamodb_table.user_stats.name
      WCDS_API_KEY          = var.wcds_api_key
    }
  }

  tags = {
    Environment = var.environment
    Module      = "analytics"
  }
}

data "archive_file" "update_login_stats_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_update_login_stats.zip"
  source_dir  = "${path.root}/../infrastructure/functions/analytics/fn_update_login_stats"
}

resource "aws_lambda_function" "update_login_stats" {
  function_name    = "wcds-${var.environment}-update-login-stats"
  filename         = data.archive_file.update_login_stats_zip.output_path
  source_code_hash = data.archive_file.update_login_stats_zip.output_base64sha256
  runtime          = "python3.11"
  handler          = "lambda_function.lambda_handler"
  role             = aws_iam_role.lambda_role.arn
  timeout          = 30

  environment {
    variables = {
      USER_STATS_TABLE_NAME = aws_dynamodb_table.user_stats.name
      WCDS_API_KEY          = var.wcds_api_key
    }
  }

  tags = {
    Environment = var.environment
    Module      = "analytics"
  }
}

resource "aws_apigatewayv2_api" "analytics_api" {
  name          = "wcds-analytics-api-${var.environment}"
  protocol_type = "HTTP"

  cors_configuration {
    allow_origins = ["*"]
    allow_methods = ["GET", "POST", "OPTIONS"]
    allow_headers = ["Content-Type", "x-api-key", "Authorization"]
    max_age       = 86400
  }

  tags = {
    Environment = var.environment
    Module      = "analytics"
  }
}

resource "aws_apigatewayv2_integration" "submit_feedback" {
  api_id                 = aws_apigatewayv2_api.analytics_api.id
  integration_type       = "AWS_PROXY"
  integration_uri        = aws_lambda_function.submit_feedback.invoke_arn
  payload_format_version = "2.0"
}

resource "aws_apigatewayv2_integration" "get_feedback" {
  api_id                 = aws_apigatewayv2_api.analytics_api.id
  integration_type       = "AWS_PROXY"
  integration_uri        = aws_lambda_function.get_feedback.invoke_arn
  payload_format_version = "2.0"
}

resource "aws_apigatewayv2_integration" "get_statistics" {
  api_id                 = aws_apigatewayv2_api.analytics_api.id
  integration_type       = "AWS_PROXY"
  integration_uri        = aws_lambda_function.get_statistics.invoke_arn
  payload_format_version = "2.0"
}

resource "aws_apigatewayv2_integration" "update_login_stats" {
  api_id                 = aws_apigatewayv2_api.analytics_api.id
  integration_type       = "AWS_PROXY"
  integration_uri        = aws_lambda_function.update_login_stats.invoke_arn
  payload_format_version = "2.0"
}

resource "aws_apigatewayv2_route" "submit_feedback" {
  api_id    = aws_apigatewayv2_api.analytics_api.id
  route_key = "POST /feedback"
  target    = "integrations/${aws_apigatewayv2_integration.submit_feedback.id}"
}

resource "aws_apigatewayv2_route" "get_feedback" {
  api_id    = aws_apigatewayv2_api.analytics_api.id
  route_key = "GET /feedback"
  target    = "integrations/${aws_apigatewayv2_integration.get_feedback.id}"
}

resource "aws_apigatewayv2_route" "get_statistics" {
  api_id    = aws_apigatewayv2_api.analytics_api.id
  route_key = "GET /statistics"
  target    = "integrations/${aws_apigatewayv2_integration.get_statistics.id}"
}

resource "aws_apigatewayv2_route" "update_login_stats" {
  api_id    = aws_apigatewayv2_api.analytics_api.id
  route_key = "POST /statistics/login"
  target    = "integrations/${aws_apigatewayv2_integration.update_login_stats.id}"
}

resource "aws_apigatewayv2_stage" "analytics_stage" {
  api_id      = aws_apigatewayv2_api.analytics_api.id
  name        = "$default"
  auto_deploy = true
}

resource "aws_lambda_permission" "submit_feedback_permission" {
  statement_id  = "AllowApiGatewayInvokeSubmitFeedback"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.submit_feedback.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.analytics_api.execution_arn}/*/*"
}

resource "aws_lambda_permission" "get_feedback_permission" {
  statement_id  = "AllowApiGatewayInvokeGetFeedback"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.get_feedback.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.analytics_api.execution_arn}/*/*"
}

resource "aws_lambda_permission" "get_statistics_permission" {
  statement_id  = "AllowApiGatewayInvokeGetStatistics"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.get_statistics.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.analytics_api.execution_arn}/*/*"
}

resource "aws_lambda_permission" "update_login_stats_permission" {
  statement_id  = "AllowApiGatewayInvokeUpdateLoginStats"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.update_login_stats.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.analytics_api.execution_arn}/*/*"
}
