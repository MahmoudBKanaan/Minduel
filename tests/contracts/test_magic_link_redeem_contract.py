from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
API = yaml.safe_load((ROOT / "contracts" / "openapi" / "minduel-v1.yaml").read_text(encoding="utf-8"))


def test_magic_link_redeem_contract_is_bounded_and_idempotent() -> None:
    operation = API["paths"]["/auth/magic-link/redeem"]["post"]
    assert operation["operationId"] == "MagicLinkRedeem"
    assert operation["x-full-path"] == "/v1/auth/magic-link/redeem"
    assert "#/components/parameters/IdempotencyKey" in {
        parameter["$ref"] for parameter in operation["parameters"]
    }
    request = API["components"]["schemas"]["MagicLinkRedeemRequest"]
    assert request["properties"]["token"]["maxLength"] == 4096
    assert request["properties"]["deviceId"]["format"] == "uuid"
    assert request["properties"]["deviceName"]["maxLength"] == 100
    response = API["components"]["schemas"]["MagicLinkRedeemResponse"]
    assert set(response["required"]) == set(response["properties"])
