output "healthz_url" {
  description = "The local health endpoint available after apply."
  value       = "http://localhost:${var.host_port}/healthz"
}

output "container_id" {
  description = "The ID of the Docker container managed by Terraform."
  value       = docker_container.app.id
}
