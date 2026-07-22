$ErrorActionPreference = 'Stop'
opa test $PSScriptRoot
if ($args.Count -eq 1) {
  opa eval --fail --input $args[0] --data $PSScriptRoot 'count(data.minduel.infrastructure.terraform.deny) == 0'
}
