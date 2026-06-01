output "api_endpoint" {
  description = "Auth API Gateway base URL"
  value       = aws_apigatewayv2_api.auth_api.api_endpoint
}

output "register_url" {
  description = "POST /auth/register"
  value       = "${aws_apigatewayv2_api.auth_api.api_endpoint}/auth/register"
}

output "login_url" {
  description = "POST /auth/login"
  value       = "${aws_apigatewayv2_api.auth_api.api_endpoint}/auth/login"
}

output "security_check_url" {
  description = "POST /auth/security_check"
  value       = "${aws_apigatewayv2_api.auth_api.api_endpoint}/auth/security_check"
}


output "cognito_user_pool_id" {
  description = "Cognito User Pool ID"
  value       = aws_cognito_user_pool.wcds_pool.id
}

output "cognito_client_id" {
  description = "Cognito App Client ID"
  value       = aws_cognito_user_pool_client.wcds_client.id
}
