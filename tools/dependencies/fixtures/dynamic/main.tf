terraform {
  required_version = ">= 1.15"
  required_providers {
    test = {
      source = "example/test"
      version = "~> 1.0"
    }
  }
}

