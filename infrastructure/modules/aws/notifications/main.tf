resource "aws_dynamodb_table" "notifications" {
  name         = "wcds_notifications"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "user_id"
  range_key    = "notification_id"

  attribute {
    name = "user_id"
    type = "S"
  }

  attribute {
    name = "notification_id"
    type = "S"
  }

  tags = {
    Environment = var.environment
    Module      = "notifications"
  }
}

resource "aws_sns_topic" "notifications" {
  name = "wcds-notifications-${var.environment}"

  tags = {
    Environment = var.environment
    Module      = "notifications"
  }
}

resource "aws_sqs_queue" "notification_save_queue" {
  name                      = "wcds-notification-queue-${var.environment}"
  visibility_timeout_seconds = 300
  message_retention_seconds  = 86400

  tags = {
    Environment = var.environment
    Module      = "notifications"
  }
}

resource "aws_sqs_queue" "email_queue" {
  name                      = "wcds-email-queue-${var.environment}"
  visibility_timeout_seconds = 300
  message_retention_seconds  = 86400

  tags = {
    Environment = var.environment
    Module      = "notifications"
  }
}

resource "aws_sns_topic_subscription" "to_notification_queue" {
  topic_arn = aws_sns_topic.notifications.arn
  protocol  = "sqs"
  endpoint  = aws_sqs_queue.notification_save_queue.arn
}

resource "aws_sns_topic_subscription" "to_email_queue" {
  topic_arn = aws_sns_topic.notifications.arn
  protocol  = "sqs"
  endpoint  = aws_sqs_queue.email_queue.arn
}

resource "aws_sqs_queue_policy" "notification_save_policy" {
  queue_url = aws_sqs_queue.notification_save_queue.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "sns.amazonaws.com" }
      Action    = "sqs:SendMessage"
      Resource  = aws_sqs_queue.notification_save_queue.arn
      Condition = { ArnEquals = { "aws:SourceArn" = aws_sns_topic.notifications.arn } }
    }]
  })
}

resource "aws_sqs_queue_policy" "email_policy" {
  queue_url = aws_sqs_queue.email_queue.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "sns.amazonaws.com" }
      Action    = "sqs:SendMessage"
      Resource  = aws_sqs_queue.email_queue.arn
      Condition = { ArnEquals = { "aws:SourceArn" = aws_sns_topic.notifications.arn } }
    }]
  })
}

resource "aws_iam_role" "lambda_role" {
  name = "wcds-notifications-lambda-role-${var.environment}"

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
    Module      = "notifications"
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

resource "aws_iam_role_policy_attachment" "lambda_sns_access" {
  role       = aws_iam_role.lambda_role.name
  policy_arn = "arn:aws:iam::aws:policy/AmazonSNSFullAccess"
}

resource "aws_iam_role_policy_attachment" "lambda_sqs_access" {
  role       = aws_iam_role.lambda_role.name
  policy_arn = "arn:aws:iam::aws:policy/AmazonSQSFullAccess"
}

resource "aws_iam_role_policy" "lambda_ses" {
  name = "wcds-notifications-lambda-ses-${var.environment}"
  role = aws_iam_role.lambda_role.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Action = [
        "ses:SendEmail",
        "ses:SendRawEmail",
      ]
      Resource = "*"
    }]
  })
}

data "archive_file" "notification_trigger_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_notification_trigger.zip"
  source_dir  = "${path.root}/../infrastructure/functions/notifications/fn_notification_trigger"
}

resource "aws_lambda_function" "notification_trigger" {
  function_name    = "wcds-notification-trigger-${var.environment}"
  filename         = data.archive_file.notification_trigger_zip.output_path
  source_code_hash = data.archive_file.notification_trigger_zip.output_base64sha256
  runtime          = "python3.11"
  handler          = "lambda_function.lambda_handler"
  role             = aws_iam_role.lambda_role.arn
  timeout          = 30

  environment {
    variables = {
      SNS_TOPIC_ARN = aws_sns_topic.notifications.arn
      WCDS_API_KEY  = var.wcds_api_key
    }
  }

  tags = {
    Environment = var.environment
    Module      = "notifications"
  }
}

data "archive_file" "notification_save_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_notification_save.zip"
  source_dir  = "${path.root}/../infrastructure/functions/notifications/fn_notification_save"
}

resource "aws_lambda_function" "notification_save" {
  function_name    = "wcds-notification-save-${var.environment}"
  filename         = data.archive_file.notification_save_zip.output_path
  source_code_hash = data.archive_file.notification_save_zip.output_base64sha256
  runtime          = "python3.11"
  handler          = "lambda_function.lambda_handler"
  role             = aws_iam_role.lambda_role.arn
  timeout          = 30

  environment {
    variables = {
      NOTIFICATIONS_TABLE = aws_dynamodb_table.notifications.name
    }
  }

  tags = {
    Environment = var.environment
    Module      = "notifications"
  }
}

resource "aws_lambda_event_source_mapping" "notification_save_trigger" {
  event_source_arn = aws_sqs_queue.notification_save_queue.arn
  function_name    = aws_lambda_function.notification_save.arn
  batch_size       = 10
}

data "archive_file" "email_sender_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_email_sender.zip"
  source_dir  = "${path.root}/../infrastructure/functions/notifications/fn_email_sender"
}

resource "aws_lambda_function" "email_sender" {
  function_name    = "wcds-email-sender-${var.environment}"
  filename         = data.archive_file.email_sender_zip.output_path
  source_code_hash = data.archive_file.email_sender_zip.output_base64sha256
  runtime          = "python3.11"
  handler          = "lambda_function.lambda_handler"
  role             = aws_iam_role.lambda_role.arn
  timeout          = 30

  environment {
    variables = {
      SES_SENDER_EMAIL = var.ses_sender_email
    }
  }

  tags = {
    Environment = var.environment
    Module      = "notifications"
  }
}

resource "aws_lambda_event_source_mapping" "email_sender_trigger" {
  event_source_arn = aws_sqs_queue.email_queue.arn
  function_name    = aws_lambda_function.email_sender.arn
  batch_size       = 10
}

data "archive_file" "get_notifications_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_get_notifications.zip"
  source_dir  = "${path.root}/../infrastructure/functions/notifications/fn_get_notifications"
}

resource "aws_lambda_function" "get_notifications" {
  function_name    = "wcds-get-notifications-${var.environment}"
  filename         = data.archive_file.get_notifications_zip.output_path
  source_code_hash = data.archive_file.get_notifications_zip.output_base64sha256
  runtime          = "python3.11"
  handler          = "lambda_function.lambda_handler"
  role             = aws_iam_role.lambda_role.arn
  timeout          = 30

  environment {
    variables = {
      NOTIFICATIONS_TABLE = aws_dynamodb_table.notifications.name
      WCDS_API_KEY        = var.wcds_api_key
    }
  }

  tags = {
    Environment = var.environment
    Module      = "notifications"
  }
}

data "archive_file" "mark_read_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_mark_read.zip"
  source_dir  = "${path.root}/../infrastructure/functions/notifications/fn_mark_read"
}

resource "aws_lambda_function" "mark_read" {
  function_name    = "wcds-mark-read-${var.environment}"
  filename         = data.archive_file.mark_read_zip.output_path
  source_code_hash = data.archive_file.mark_read_zip.output_base64sha256
  runtime          = "python3.11"
  handler          = "lambda_function.lambda_handler"
  role             = aws_iam_role.lambda_role.arn
  timeout          = 30

  environment {
    variables = {
      NOTIFICATIONS_TABLE = aws_dynamodb_table.notifications.name
      WCDS_API_KEY        = var.wcds_api_key
    }
  }

  tags = {
    Environment = var.environment
    Module      = "notifications"
  }
}

resource "aws_apigatewayv2_api" "notifications_api" {
  name          = "wcds-notifications-api-${var.environment}"
  protocol_type = "HTTP"

  cors_configuration {
    allow_origins = ["*"]
    allow_methods = ["GET", "PATCH", "POST", "OPTIONS"]
    allow_headers = ["Content-Type", "x-api-key", "Authorization"]
    max_age       = 86400
  }

  tags = {
    Environment = var.environment
    Module      = "notifications"
  }
}

resource "aws_apigatewayv2_stage" "notifications_stage" {
  api_id      = aws_apigatewayv2_api.notifications_api.id
  name        = "$default"
  auto_deploy = true

  depends_on = [
    aws_apigatewayv2_route.notification_trigger_route,
    aws_apigatewayv2_route.get_notifications_route,
    aws_apigatewayv2_route.mark_read_route
  ]
}

resource "aws_apigatewayv2_integration" "notification_trigger_integration" {
  api_id                 = aws_apigatewayv2_api.notifications_api.id
  integration_type       = "AWS_PROXY"
  integration_uri        = aws_lambda_function.notification_trigger.invoke_arn
  payload_format_version = "2.0"
}

resource "aws_apigatewayv2_integration" "get_notifications_integration" {
  api_id                 = aws_apigatewayv2_api.notifications_api.id
  integration_type       = "AWS_PROXY"
  integration_uri        = aws_lambda_function.get_notifications.invoke_arn
  payload_format_version = "2.0"
}

resource "aws_apigatewayv2_integration" "mark_read_integration" {
  api_id                 = aws_apigatewayv2_api.notifications_api.id
  integration_type       = "AWS_PROXY"
  integration_uri        = aws_lambda_function.mark_read.invoke_arn
  payload_format_version = "2.0"
}

resource "aws_apigatewayv2_route" "notification_trigger_route" {
  api_id    = aws_apigatewayv2_api.notifications_api.id
  route_key = "POST /notifications/trigger"
  target    = "integrations/${aws_apigatewayv2_integration.notification_trigger_integration.id}"
}

resource "aws_apigatewayv2_route" "get_notifications_route" {
  api_id    = aws_apigatewayv2_api.notifications_api.id
  route_key = "GET /notifications"
  target    = "integrations/${aws_apigatewayv2_integration.get_notifications_integration.id}"
}

resource "aws_apigatewayv2_route" "mark_read_route" {
  api_id    = aws_apigatewayv2_api.notifications_api.id
  route_key = "PATCH /notifications/{id}/read"
  target    = "integrations/${aws_apigatewayv2_integration.mark_read_integration.id}"
}

resource "aws_lambda_permission" "notification_trigger_permission" {
  statement_id  = "AllowAPIGatewayInvoke"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.notification_trigger.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.notifications_api.execution_arn}/*/*"
}

resource "aws_lambda_permission" "get_notifications_permission" {
  statement_id  = "AllowAPIGatewayInvoke"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.get_notifications.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.notifications_api.execution_arn}/*/*"
}

resource "aws_lambda_permission" "mark_read_permission" {
  statement_id  = "AllowAPIGatewayInvoke"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.mark_read.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.notifications_api.execution_arn}/*/*"
}
