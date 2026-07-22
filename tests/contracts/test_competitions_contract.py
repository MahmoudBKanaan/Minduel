from pathlib import Path
import yaml

ROOT = Path(__file__).resolve().parents[2]
API = yaml.safe_load((ROOT / "contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))

def test_competition_search_is_bounded_localized_and_cursor_based() -> None:
    op = API["paths"]["/competitions"]["get"]
    assert op["operationId"] == "ListCompetitions"
    params = {p.get("name"): p for p in op["parameters"] if "name" in p}
    assert params["language"]["required"] is True
    assert params["limit"]["schema"]["maximum"] == 100
    assert params["search"]["schema"]["x-max-graphemes"] == 100
    assert {"cursor", "categories", "difficulty", "warningsExcluded"} <= set(params)

def test_competition_response_is_versioned_and_activity_is_coarse() -> None:
    item = API["components"]["schemas"]["CompetitionSummary"]
    assert {"competitionId", "competitionVersionId", "title", "summary", "category", "difficulty", "warnings"} == set(item["required"])
    response = API["components"]["schemas"]["ListCompetitionsResponse"]
    assert response["properties"]["activityBucket"]["enum"] == ["QUIET", "MODERATE", "ACTIVE"]

def test_catalogue_boundary_models_are_not_persistence_entities() -> None:
    root = ROOT / "backend/catalogue/src/main/java/com/minduel/catalogue/api/model"
    for name in ("ListCompetitionsRequest.java", "ListCompetitionsResponse.java"):
        text = (root / name).read_text(encoding="utf-8")
        assert "@Generated" in text and "jakarta.persistence" not in text and "javax.persistence" not in text

def test_competition_detail_is_exact_version_localized_and_joinable() -> None:
    op=API["paths"]["/competitions/{competitionVersionId}"]["get"]
    assert op["operationId"]=="GetCompetition"
    response=API["components"]["schemas"]["GetCompetitionResponse"]
    assert set(response["required"])=={"id","conceptualId","version","title","description","examples","difficulty","duration","warnings","activityBucket","joinable"}
    root=ROOT/"backend/catalogue/src/main/java/com/minduel/catalogue/api/model"
    for name in ("GetCompetitionRequest.java","GetCompetitionResponse.java"):
        text=(root/name).read_text(encoding="utf-8"); assert "@Generated" in text and "persistence" not in text

def test_list_competitions_clients_are_drift_registered() -> None:
    drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert "ListCompetitionsApi.kt" in drift and "listCompetitions.ts" in drift
