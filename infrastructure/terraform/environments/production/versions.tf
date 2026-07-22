terraform {
  required_version = "= 1.15.5"
  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "= 7.39.0"















    }















  }
  backend "gcs" {
    bucket = "minduel-production-tfstate"
    prefix = "environments/production"















  }
}





