import {render, screen} from "@testing-library/react";
import {describe, expect, it} from "vitest";
import ar from "../i18n/ar/errors.json";
import en from "../i18n/en/errors.json";
import {ProblemMessage} from "../i18n/ProblemMessage";

describe("AUTH_REQUIRED presentation", () => {
  it("provides neutral bilingual messages", () => {
    expect(en["error.auth_required"]).toBe("Please sign in to continue.");
    expect(ar["error.auth_required"]).toBe("يرجى تسجيل الدخول للمتابعة.");
    expect(`${en["error.auth_required"]} ${ar["error.auth_required"]}`).not.toMatch(
      /token|threshold|account state/i,
    );
  });

  it("provides neutral account eligibility messages without private reasons", () => {
    expect(en["error.account_not_eligible"]).toBe("This action is not available.");
    expect(ar["error.account_not_eligible"]).toBe("هذا الإجراء غير متاح.");
    expect(en["error.account_not_eligible"]).not.toMatch(/age|consent|status|threshold/i);
    expect(ar["error.account_not_eligible"]).not.toContain("18");
  });

  it("provides neutral object authorization messages without object state", () => {
    expect(en["error.object_forbidden"]).toBe("This item is not available.");
    expect(ar["error.object_forbidden"]).toBe("هذا العنصر غير متاح.");
    expect(en["error.object_forbidden"]).not.toMatch(/owner|exists|state|threshold/i);
  });

  it("provides neutral validation messages without submitted values or limits", () => {
    expect(en["error.validation_failed"]).toBe("Check the entered information and try again.");
    expect(ar["error.validation_failed"]).toBe("تحقق من المعلومات المدخلة وحاول مرة أخرى.");
    expect(en["error.validation_failed"]).not.toMatch(/value|threshold|limit|correlation/i);
  });

  it("provides neutral payload-size messages without limits", () => {
    expect(en["error.payload_too_large"]).toBe("The submitted content is too large.");
    expect(ar["error.payload_too_large"]).toBe("المحتوى المرسل كبير جدًا.");
    expect(en["error.payload_too_large"]).not.toMatch(/byte|limit|threshold|correlation/i);
  });

  it("provides neutral unsupported-format messages without allow-list details", () => {
    expect(en["error.unsupported_media_type"]).toBe("This content format is not supported.");
    expect(ar["error.unsupported_media_type"]).toBe("تنسيق هذا المحتوى غير مدعوم.");
    expect(en["error.unsupported_media_type"]).not.toMatch(/allowed|detected|header|threshold/i);
  });

  it("provides neutral rate-limit messages without counters or windows", () => {
    expect(en["error.rate_limited"]).toBe("Please wait and try again.");
    expect(ar["error.rate_limited"]).toBe("يرجى الانتظار والمحاولة مرة أخرى.");
    expect(en["error.rate_limited"]).not.toMatch(/count|window|threshold|limit|correlation/i);
  });

  it("provides neutral queue-conflict messages without active object details", () => {
    expect(en["error.queue_conflict"]).toBe("This request cannot be completed right now.");
    expect(ar["error.queue_conflict"]).toBe("لا يمكن إكمال هذا الطلب الآن.");
    expect(en["error.queue_conflict"]).not.toMatch(/queue|battle|reservation|partition|threshold/i);
  });

  it("provides neutral queue-eligibility messages without failed requirements", () => {
    expect(en["error.queue_not_eligible"]).toBe("Matching is not available right now.");
    expect(ar["error.queue_not_eligible"]).toBe("المطابقة غير متاحة الآن.");
    expect(en["error.queue_not_eligible"]).not.toMatch(
      /age|consent|microphone|requirement|threshold/i,
    );
  });

  it("provides neutral expired-match messages without lease details", () => {
    expect(en["error.match_reservation_expired"]).toBe("This match is no longer available.");
    expect(ar["error.match_reservation_expired"]).toBe("هذه المطابقة لم تعد متاحة.");
    expect(en["error.match_reservation_expired"]).not.toMatch(/lease|expires|opponent|threshold/i);
  });

  it("provides neutral battle-state messages without authoritative internals", () => {
    expect(en["error.battle_state_conflict"]).toBe("This action is not available at this stage.");
    expect(ar["error.battle_state_conflict"]).toBe("هذا الإجراء غير متاح في هذه المرحلة.");
    expect(en["error.battle_state_conflict"]).not.toMatch(/state|sequence|round|threshold/i);
  });

  it("provides neutral stale-sequence messages without sequence values", () => {
    expect(en["error.stale_sequence"]).toBe("The latest information is being restored. Try again.");
    expect(ar["error.stale_sequence"]).toBe("تجري استعادة أحدث المعلومات. حاول مرة أخرى.");
    expect(en["error.stale_sequence"]).not.toMatch(/sequence|expected|actual|history|threshold/i);
  });

  it("provides neutral duplicate-command messages without request details", () => {
    expect(en["error.duplicate_command"]).toBe("Your previous request was already completed.");
    expect(ar["error.duplicate_command"]).toBe("تم إكمال طلبك السابق بالفعل.");
    expect(en["error.duplicate_command"]).not.toMatch(/key|hash|payload|threshold|correlation/i);
  });

  it("provides neutral score-range messages without values or opponent data", () => {
    expect(en["error.score_out_of_range"]).toBe("Enter a valid score.");
    expect(ar["error.score_out_of_range"]).toBe("أدخل درجة صالحة.");
    expect(en["error.score_out_of_range"]).not.toMatch(/0|10|opponent|submitted|threshold/i);
  });

  it("provides neutral duplicate-score messages without values or recipients", () => {
    expect(en["error.score_already_submitted"]).toBe("This score response was already completed.");
    expect(ar["error.score_already_submitted"]).toBe("تم إكمال استجابة الدرجة بالفعل.");
    expect(en["error.score_already_submitted"]).not.toMatch(/value|opponent|round|threshold/i);
  });

  it("provides neutral final-fairness messages without response or strike data", () => {
    expect(en["error.fairness_already_submitted"]).toBe("This response was already completed.");
    expect(ar["error.fairness_already_submitted"]).toBe("تم إكمال هذه الاستجابة بالفعل.");
    expect(en["error.fairness_already_submitted"]).not.toMatch(
      /fair|unfair|strike|score|threshold/i,
    );
  });

  it("provides neutral inactive-content messages without version details", () => {
    expect(en["error.content_not_active"]).toBe("This content is currently unavailable.");
    expect(ar["error.content_not_active"]).toBe("هذا المحتوى غير متاح حاليًا.");
    expect(en["error.content_not_active"]).not.toMatch(/version|state|activation|threshold/i);
  });

  it("provides neutral dependency messages without service topology", () => {
    expect(en["error.dependency_unavailable"]).toBe(
      "The service is temporarily unavailable. Try again.",
    );
    expect(ar["error.dependency_unavailable"]).toBe("الخدمة غير متاحة مؤقتًا. حاول مرة أخرى.");
    expect(en["error.dependency_unavailable"]).not.toMatch(/database|redis|host|port|threshold/i);
  });

  it("provides neutral maintenance messages without schedule details", () => {
    expect(en["error.maintenance_mode"]).toBe(
      "This feature is temporarily unavailable. Try again later.",
    );
    expect(ar["error.maintenance_mode"]).toBe("هذه الميزة غير متاحة مؤقتًا. حاول مرة أخرى لاحقًا.");
    expect(en["error.maintenance_mode"]).not.toMatch(/flag|deployment|schedule|threshold/i);
  });

  it("provides neutral unsupported-language messages without locale details", () => {
    expect(en["error.language_unsupported"]).toBe("Choose a supported language.");
    expect(ar["error.language_unsupported"]).toBe("اختر لغة مدعومة.");
    expect(en["error.language_unsupported"]).not.toMatch(/locale|submitted|fallback|threshold/i);
  });

  it("provides neutral alias messages without submitted text or rule details", () => {
    expect(en["error.alias_invalid"]).toBe("Choose a different alias.");
    expect(ar["error.alias_invalid"]).toBe("اختر اسمًا مستعارًا مختلفًا.");
    expect(en["error.alias_invalid"]).not.toMatch(/submitted|matched|rule|threshold/i);
  });

  it("provides neutral profile-text messages without content or rule details", () => {
    expect(en["error.profile_text_invalid"]).toBe("Review your profile text and try again.");
    expect(ar["error.profile_text_invalid"]).toBe("راجع نص الملف الشخصي وحاول مرة أخرى.");
    expect(en["error.profile_text_invalid"]).not.toMatch(/submitted|matched|rule|threshold/i);
  });

  it("provides neutral email messages without address or domain details", () => {
    expect(en["error.email_invalid"]).toBe("Enter a valid email address.");
    expect(ar["error.email_invalid"]).toBe("أدخل عنوان بريد إلكتروني صالحًا.");
    expect(en["error.email_invalid"]).not.toMatch(/@|domain|parser|threshold/i);
  });

  it("provides neutral assessment-item messages without IDs or version data", () => {
    expect(en["error.assessment_item_invalid"]).toBe("This assessment item is unavailable.");
    expect(ar["error.assessment_item_invalid"]).toBe("عنصر التقييم هذا غير متاح.");
    expect(en["error.assessment_item_invalid"]).not.toMatch(/version|identifier|answer|threshold/i);
  });

  it("provides neutral assessment-answer messages without option values", () => {
    expect(en["error.assessment_answer_invalid"]).toBe("Choose one of the available answers.");
    expect(ar["error.assessment_answer_invalid"]).toBe("اختر إحدى الإجابات المتاحة.");
    expect(en["error.assessment_answer_invalid"]).not.toMatch(/-1|submitted|threshold/i);
  });

  it("provides neutral competition messages without ID or version details", () => {
    expect(en["error.competition_invalid"]).toBe("Choose an available competition.");
    expect(ar["error.competition_invalid"]).toBe("اختر منافسة متاحة.");
    expect(en["error.competition_invalid"]).not.toMatch(/identifier|version|state|threshold/i);
  });

  it("provides neutral search messages without query or limit details", () => {
    expect(en["error.search_invalid"]).toBe("Review your search and try again.");
    expect(ar["error.search_invalid"]).toBe("راجع البحث وحاول مرة أخرى.");
    expect(en["error.search_invalid"]).not.toMatch(/query|match|limit|threshold/i);
  });

  it("provides neutral fairness messages without values, scores, or strikes", () => {
    expect(en["error.fairness_invalid"]).toBe("Choose an available response.");
    expect(ar["error.fairness_invalid"]).toBe("اختر استجابة متاحة.");
    expect(en["error.fairness_invalid"]).not.toMatch(/fair|unfair|score|strike|threshold/i);
  });

  it("provides neutral report-reason messages without taxonomy details", () => {
    expect(en["error.report_reason_invalid"]).toBe("Choose an available report reason.");
    expect(ar["error.report_reason_invalid"]).toBe("اختر سببًا متاحًا للبلاغ.");
    expect(en["error.report_reason_invalid"]).not.toMatch(/taxonomy|submitted|code|threshold/i);
  });

  it("provides neutral report-note messages without text or limit details", () => {
    expect(en["error.report_note_invalid"]).toBe("Review the report note and try again.");
    expect(ar["error.report_note_invalid"]).toBe("راجع ملاحظة البلاغ وحاول مرة أخرى.");
    expect(en["error.report_note_invalid"]).not.toMatch(/length|limit|matched|threshold/i);
  });

  it("provides neutral command-ID messages without parser details", () => {
    expect(en["error.command_id_invalid"]).toBe("The request identifier is invalid.");
    expect(ar["error.command_id_invalid"]).toBe("معرّف الطلب غير صالح.");
    expect(en["error.command_id_invalid"]).not.toMatch(/uuid|version|parser|threshold/i);
  });

  it("provides neutral sequence messages without values or windows", () => {
    expect(en["error.sequence_invalid"]).toBe("Refresh and try the request again.");
    expect(ar["error.sequence_invalid"]).toBe("حدّث الصفحة وحاول تنفيذ الطلب مرة أخرى.");
    expect(en["error.sequence_invalid"]).not.toMatch(/sequence|window|minimum|maximum|threshold/i);
  });

  it("provides neutral push-token messages without token or device data", () => {
    expect(en["error.push_token_invalid"]).toBe("The notification setting could not be updated.");
    expect(ar["error.push_token_invalid"]).toBe("تعذر تحديث إعداد الإشعارات.");
    expect(en["error.push_token_invalid"]).not.toMatch(/token|device|provider|length|threshold/i);
  });

  it("provides neutral import messages without file or row details", () => {
    expect(en["error.import_invalid"]).toBe("The import could not be accepted.");
    expect(ar["error.import_invalid"]).toBe("تعذر قبول الاستيراد.");
    expect(en["error.import_invalid"]).not.toMatch(/file|payload|row|parser|threshold/i);
  });

  it("renders the correlation ID separately from the translated message", () => {
    const translations: Record<string, string> = {
      "error.auth_required": en["error.auth_required"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "AUTH_REQUIRED", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e001"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.auth_required"])).toBeInTheDocument();
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent(
      "Reference: 0190c9ec-4bd8-7d7f-8a54-13ae7df1e001",
    );
    expect(screen.getByText(en["error.auth_required"])).not.toHaveTextContent("0190c9ec");
  });

  it("keeps an account eligibility correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.account_not_eligible": en["error.account_not_eligible"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "ACCOUNT_NOT_ELIGIBLE",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e002",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.account_not_eligible"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps an object-forbidden correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.object_forbidden": en["error.object_forbidden"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "OBJECT_FORBIDDEN", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e003"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.object_forbidden"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a validation correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.validation_failed": en["error.validation_failed"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "VALIDATION_FAILED", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e004"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.validation_failed"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a payload-size correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.payload_too_large": en["error.payload_too_large"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "PAYLOAD_TOO_LARGE", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e005"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.payload_too_large"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps an unsupported-format correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.unsupported_media_type": en["error.unsupported_media_type"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "UNSUPPORTED_MEDIA_TYPE",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e006",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.unsupported_media_type"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a rate-limit correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.rate_limited": en["error.rate_limited"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "RATE_LIMITED", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e007"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.rate_limited"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a queue-conflict correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.queue_conflict": en["error.queue_conflict"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "QUEUE_CONFLICT", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e008"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.queue_conflict"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a queue-eligibility correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.queue_not_eligible": en["error.queue_not_eligible"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "QUEUE_NOT_ELIGIBLE",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e009",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.queue_not_eligible"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps an expired-match correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.match_reservation_expired": en["error.match_reservation_expired"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "MATCH_RESERVATION_EXPIRED",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e010",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.match_reservation_expired"])).not.toHaveTextContent(
      "0190c9ec",
    );
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a battle-state correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.battle_state_conflict": en["error.battle_state_conflict"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "BATTLE_STATE_CONFLICT",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e011",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.battle_state_conflict"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a stale-sequence correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.stale_sequence": en["error.stale_sequence"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "STALE_SEQUENCE", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e012"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.stale_sequence"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a duplicate-command correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.duplicate_command": en["error.duplicate_command"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "DUPLICATE_COMMAND", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e013"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.duplicate_command"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a score-range correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.score_out_of_range": en["error.score_out_of_range"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "SCORE_OUT_OF_RANGE",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e014",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.score_out_of_range"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a duplicate-score correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.score_already_submitted": en["error.score_already_submitted"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "SCORE_ALREADY_SUBMITTED",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e015",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.score_already_submitted"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a final-fairness correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.fairness_already_submitted": en["error.fairness_already_submitted"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "FAIRNESS_ALREADY_SUBMITTED",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e016",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.fairness_already_submitted"])).not.toHaveTextContent(
      "0190c9ec",
    );
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps an inactive-content correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.content_not_active": en["error.content_not_active"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "CONTENT_NOT_ACTIVE",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e017",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.content_not_active"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a dependency correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.dependency_unavailable": en["error.dependency_unavailable"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "DEPENDENCY_UNAVAILABLE",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e018",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.dependency_unavailable"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a maintenance correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.maintenance_mode": en["error.maintenance_mode"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "MAINTENANCE_MODE", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e019"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.maintenance_mode"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps an unsupported-language correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.language_unsupported": en["error.language_unsupported"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "LANGUAGE_UNSUPPORTED",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e020",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.language_unsupported"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps an alias correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.alias_invalid": en["error.alias_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "ALIAS_INVALID", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e021"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.alias_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a profile-text correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.profile_text_invalid": en["error.profile_text_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "PROFILE_TEXT_INVALID",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e022",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.profile_text_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps an email correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.email_invalid": en["error.email_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "EMAIL_INVALID", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e023"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.email_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps an assessment-item correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.assessment_item_invalid": en["error.assessment_item_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "ASSESSMENT_ITEM_INVALID",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e024",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.assessment_item_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps an assessment-answer correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.assessment_answer_invalid": en["error.assessment_answer_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "ASSESSMENT_ANSWER_INVALID",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e025",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.assessment_answer_invalid"])).not.toHaveTextContent(
      "0190c9ec",
    );
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a competition correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.competition_invalid": en["error.competition_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "COMPETITION_INVALID",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e026",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.competition_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a search correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.search_invalid": en["error.search_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "SEARCH_INVALID", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e027"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.search_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a fairness correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.fairness_invalid": en["error.fairness_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "FAIRNESS_INVALID", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e028"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.fairness_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a report-reason correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.report_reason_invalid": en["error.report_reason_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "REPORT_REASON_INVALID",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e029",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.report_reason_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a report-note correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.report_note_invalid": en["error.report_note_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "REPORT_NOTE_INVALID",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e030",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.report_note_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a command-ID correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.command_id_invalid": en["error.command_id_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "COMMAND_ID_INVALID",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e031",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.command_id_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a sequence correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.sequence_invalid": en["error.sequence_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "SEQUENCE_INVALID", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e032"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.sequence_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps a push-token correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.push_token_invalid": en["error.push_token_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{
          code: "PUSH_TOKEN_INVALID",
          correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e033",
        }}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.push_token_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });

  it("keeps an import correlation ID separate", () => {
    const translations: Record<string, string> = {
      "error.import_invalid": en["error.import_invalid"],
      "error.correlation_id_label": "Reference",
    };
    render(
      <ProblemMessage
        problem={{code: "IMPORT_INVALID", correlationId: "0190c9ec-4bd8-7d7f-8a54-13ae7df1e034"}}
        translate={(key) => translations[key] ?? key}
      />,
    );
    expect(screen.getByText(en["error.import_invalid"])).not.toHaveTextContent("0190c9ec");
    expect(screen.getByTestId("problem-correlation-id")).toHaveTextContent("0190c9ec-4bd8");
  });
});
