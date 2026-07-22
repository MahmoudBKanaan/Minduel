# Production environment

Dedicated production project, production-only impersonated identity and `minduel-production-tfstate` state.
The region is fixed to Dammam (`me-central2`), application/media groups require two regional zones, and the
resource-location policy denies locations outside Dammam unless an approved transfer value is explicitly
added. Database, Redis, observability and internal services resolve only in the private zone. The only public
records created are `api`, `media` and `admin`; adding another exposure requires reviewed code and policy.
