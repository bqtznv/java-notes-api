variable "image" {
  description = "The published Java Notes API image pinned to its full Git commit SHA."
  type        = string
  default     = "ghcr.io/bqtznv/java-notes-api:8b7bf601021c053fd000177d33f09aa2254a1ed3"
}

variable "internal_port" {
  description = "The port the service listens on inside its container."
  type        = number
  default     = 8080
}

variable "host_port" {
  description = "The local port used to reach the service on this machine."
  type        = number
  default     = 8080
}

variable "restart_policy" {
  description = "The Docker restart policy: no, on-failure, always or unless-stopped."
  type        = string
  default     = "no"
}
