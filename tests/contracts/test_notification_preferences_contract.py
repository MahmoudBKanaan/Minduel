from pathlib import Path
import yaml
ROOT=Path(__file__).parents[2]

def test_notification_preferences_contract_has_no_request_fields_and_all_channels():
 api=yaml.safe_load((ROOT/"contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
 operation=api["paths"]["/notifications/preferences"]["get"]
 assert operation["operationId"]=="GetNotificationPreferences"
 assert operation["parameters"]==[{"$ref":"#/components/parameters/ClientCorrelationId"}]
 response=api["components"]["schemas"]["GetNotificationPreferencesResponse"]
 assert set(response["required"])=={"match","accountSecurity","moderation","operations","marketing","version"}
 assert response["properties"]["version"]["minimum"]==0

def test_notification_preferences_boundaries_are_generated_without_jpa():
 root=ROOT/"backend/notification/src/main/java/com/minduel/notification/api/model"
 for name in ("GetNotificationPreferencesRequest.java","GetNotificationPreferencesResponse.java"):
  source=(root/name).read_text(encoding="utf-8"); assert "@Generated" in source and "jakarta.persistence" not in source and "@Entity" not in source

def test_get_notification_preferences_clients_are_generated_and_drift_registered():
 drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
 assert (ROOT/"android/core-network/src/main/kotlin/com/minduel/api/generated/GetNotificationPreferencesApi.kt").exists()
 assert (ROOT/"admin-web/src/api/generated/getNotificationPreferences.ts").exists()
 assert "GetNotificationPreferencesApi.kt" in drift and "getNotificationPreferences.ts" in drift

def test_patch_notification_preferences_requires_explicit_values_and_expected_version():
 api=yaml.safe_load((ROOT/"contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
 operation=api["paths"]["/notifications/preferences"]["patch"]
 assert operation["operationId"]=="PatchNotificationPreferences"
 assert {"$ref":"#/components/parameters/IdempotencyKey"} in operation["parameters"]
 request=api["components"]["schemas"]["PatchNotificationPreferencesRequest"]
 assert set(request["required"])=={"match","accountSecurity","moderation","operations","marketing","expectedVersion"}
 assert request["properties"]["expectedVersion"]["minimum"]==0

def test_patch_notification_preferences_boundaries_are_generated_without_jpa():
 root=ROOT/"backend/notification/src/main/java/com/minduel/notification/api/model"
 for name in ("PatchNotificationPreferencesRequest.java","PatchNotificationPreferencesResponse.java"):
  source=(root/name).read_text(encoding="utf-8"); assert "@Generated" in source and "jakarta.persistence" not in source and "@Entity" not in source

def test_patch_notification_preferences_clients_are_generated_and_drift_registered():
 drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
 assert (ROOT/"android/core-network/src/main/kotlin/com/minduel/api/generated/PatchNotificationPreferencesApi.kt").exists()
 assert (ROOT/"admin-web/src/api/generated/patchNotificationPreferences.ts").exists()
 assert "PatchNotificationPreferencesApi.kt" in drift and "patchNotificationPreferences.ts" in drift

def test_push_token_contract_is_owned_idempotent_and_byte_bounded():
 api=yaml.safe_load((ROOT/"contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
 operation=api["paths"]["/devices/push-token"]["post"]
 assert operation["operationId"]=="RegisterPushToken"
 assert {"$ref":"#/components/parameters/IdempotencyKey"} in operation["parameters"]
 request=api["components"]["schemas"]["RegisterPushTokenRequest"]
 assert request["properties"]["provider"]["enum"]==["FCM"]
 assert request["properties"]["token"]["x-utf8-byte-maxLength"]==4096
 assert request["properties"]["token"]["writeOnly"] is True

def test_push_token_boundaries_are_generated_without_jpa():
 root=ROOT/"backend/notification/src/main/java/com/minduel/notification/api/model"
 for name in ("RegisterPushTokenRequest.java","RegisterPushTokenResponse.java"):
  source=(root/name).read_text(encoding="utf-8"); assert "@Generated" in source and "jakarta.persistence" not in source and "@Entity" not in source

def test_register_push_token_clients_are_generated_and_drift_registered():
 drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
 assert (ROOT/"android/core-network/src/main/kotlin/com/minduel/api/generated/RegisterPushTokenApi.kt").exists()
 assert (ROOT/"admin-web/src/api/generated/registerPushToken.ts").exists()
 assert "RegisterPushTokenApi.kt" in drift and "registerPushToken.ts" in drift

def test_delete_push_token_is_owned_and_uuid_scoped():
 api=yaml.safe_load((ROOT/"contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
 operation=api["paths"]["/devices/push-token/{tokenId}"]["delete"]
 assert operation["operationId"]=="DeletePushToken"
 assert operation["security"]==[{"participantOAuth2":["participant"]}]
 token_id=next(parameter for parameter in operation["parameters"] if parameter.get("name")=="tokenId")
 assert token_id["required"] is True and token_id["schema"]["format"]=="uuid"
 response=api["components"]["schemas"]["DeletePushTokenResponse"]
 assert response["required"]==["deleted"]

def test_delete_push_token_boundaries_are_generated_without_jpa():
 root=ROOT/"backend/notification/src/main/java/com/minduel/notification/api/model"
 for name in ("DeletePushTokenRequest.java","DeletePushTokenResponse.java"):
  source=(root/name).read_text(encoding="utf-8"); assert "@Generated" in source and "jakarta.persistence" not in source and "@Entity" not in source

def test_delete_push_token_clients_are_generated_and_drift_registered():
 drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
 assert (ROOT/"android/core-network/src/main/kotlin/com/minduel/api/generated/DeletePushTokenApi.kt").exists()
 assert (ROOT/"admin-web/src/api/generated/deletePushToken.ts").exists()
 assert "DeletePushTokenApi.kt" in drift and "deletePushToken.ts" in drift
