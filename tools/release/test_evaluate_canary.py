from tools.release.evaluate_canary import evaluate
def test_all_canary_thresholds_pass_at_boundary():
    assert evaluate({"healthy":True,"errorRate":.01,"apiLatencyP95Ms":300,"battleIntegrityFailures":0,"mediaJoinP95Ms":3000})["outcome"] == "PASS"
def test_each_canary_threshold_fails_closed():
    assert set(evaluate({"healthy":False,"errorRate":.02,"apiLatencyP95Ms":301,"battleIntegrityFailures":1,"mediaJoinP95Ms":3001})["failedThresholds"]) == {"health","errorRate","apiLatencyP95Ms","battleIntegrityFailures","mediaJoinP95Ms"}
