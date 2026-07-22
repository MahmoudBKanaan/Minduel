variable "project_id" {
  type = string
}
variable "name_prefix" {
  type = string
}
variable "region" {
  type    = string
  default = "me-central2"

}
variable "kms_key_name" {
  type = string
}
variable "log_retention_days" {
  type    = number
  default = 90

}
variable "metrics_retention_days" {
  type    = number
  default = 395

}
variable "traces_retention_days" {
  type    = number
  default = 30

}
variable "notification_channels" {
  type = map(object({
    display_name = string
    type         = string
    labels       = map(string)
  }))
  default = {}
  validation {
    condition     = alltrue([for channel in values(var.notification_channels) : contains(["email", "sms", "google_chat", "slack"], channel.type)])
    error_message = "Only approved alert channel types may be configured."

  }
}
variable "labels" {
  type    = map(string)
  default = {}

}





