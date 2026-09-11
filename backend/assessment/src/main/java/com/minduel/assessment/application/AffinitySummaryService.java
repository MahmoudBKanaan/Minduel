package com.minduel.assessment.application;

import com.minduel.assessment.domain.AffinityConfidence32;
import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.VectorPrecision;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Maps an owner-only Affinity Vector into approved non-diagnostic English/Arabic summary bands (KB
 * FR-008). Never exposes raw dimension values to clients as clinical scores, never references another
 * participant, and always includes a quality / non-diagnosis notice.
 */
@Service
public class AffinitySummaryService {
    public static final String QUALITY_NOTICE_EN =
            "This is a conversational affinity summary for matching and recommendations only. "
                    + "It is not a medical, psychological or clinical assessment and does not diagnose anyone.";
    public static final String QUALITY_NOTICE_AR = "هذا ملخص تقارب للمحادثة من أجل المطابقة والتوصيات فقط. "
            + "ليس تقييمًا طبيًا أو نفسيًا أو سريريًا ولا يشخص أي شخص.";

    private static final BigDecimal HIGH_THRESHOLD = new BigDecimal("0.45");
    private static final BigDecimal LOW_THRESHOLD = new BigDecimal("-0.45");
    private static final BigDecimal CONF_HIGH = new BigDecimal("0.70");
    private static final BigDecimal CONF_MEDIUM = new BigDecimal("0.40");

    public record AffinitySummaryView(
            UUID vectorVersionId,
            GetAffinitySummaryQuery.Language language,
            List<GetAffinitySummaryResult.SummarySection> sections,
            GetAffinitySummaryResult.ConfidenceBand confidenceBand,
            String qualityNotice,
            boolean matchingUseSuggested) {
        public AffinitySummaryView {
            Objects.requireNonNull(vectorVersionId, "vectorVersionId");
            Objects.requireNonNull(language, "language");
            sections = List.copyOf(sections);
            Objects.requireNonNull(confidenceBand, "confidenceBand");
            qualityNotice =
                    Objects.requireNonNull(qualityNotice, "qualityNotice").strip();
            if (qualityNotice.isEmpty() || qualityNotice.length() > 1000) {
                throw new IllegalArgumentException("qualityNotice length invalid");
            }
        }
    }

    /**
     * Builds a broad, non-diagnostic summary for the vector owner only.
     *
     * @param vectorVersionId persisted affinity vector id (owner-scoped)
     * @param vector 32-dimension values in [-1, 1]
     * @param confidence 32-dimension confidence in [0, 1]
     * @param language English or Arabic hard isolation
     * @param matchingEnabled whether the owner has enabled matching use of this vector
     */
    public AffinitySummaryView summarize(
            UUID vectorVersionId,
            AffinityVector32 vector,
            AffinityConfidence32 confidence,
            GetAffinitySummaryQuery.Language language,
            boolean matchingEnabled) {
        Objects.requireNonNull(vectorVersionId, "vectorVersionId");
        Objects.requireNonNull(vector, "vector");
        Objects.requireNonNull(confidence, "confidence");
        Objects.requireNonNull(language, "language");

        boolean arabic = language == GetAffinitySummaryQuery.Language.ar;
        List<GetAffinitySummaryResult.SummarySection> sections = new ArrayList<>();
        try (var input = getClass().getResourceAsStream("/content/acp2-owner-0.2.json")) {
            var dimensions = new com.fasterxml.jackson.databind.ObjectMapper().readTree(input).get("dimensions");
            for (var dimension : dimensions) {
                int id = dimension.get("id").asInt();
                String low = dimension.get("minus_pole").asText();
                String high = dimension.get("plus_pole").asText();
                String body = switch (pole(vector.valueAt(id))) {
                    case HIGH -> "You tend toward " + high + ".";
                    case LOW -> "You tend toward " + low + ".";
                    case BALANCED -> "Your answers balance " + low + " with " + high + ".";
                };
                sections.add(section("DIMENSION_" + id, dimension.get("name").asText(), body));
            }
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("ACP-2 dimension catalogue unavailable", failure);
        }

        GetAffinitySummaryResult.ConfidenceBand band = confidenceBand(meanConfidence(confidence));
        String notice = arabic ? QUALITY_NOTICE_AR : QUALITY_NOTICE_EN;

        return new AffinitySummaryView(vectorVersionId, language, sections, band, notice, matchingEnabled);
    }

    /** Mean confidence across 32 dimensions → LOW / MEDIUM / HIGH display band. */
    public GetAffinitySummaryResult.ConfidenceBand confidenceBand(AffinityConfidence32 confidence) {
        Objects.requireNonNull(confidence, "confidence");
        return confidenceBand(meanConfidence(confidence));
    }

    public GetAffinitySummaryResult toResult(AffinitySummaryView view, java.time.OffsetDateTime retakeAllowedAt) {
        Objects.requireNonNull(view, "view");
        return new GetAffinitySummaryResult(
                view.vectorVersionId(),
                view.sections(),
                view.confidenceBand(),
                view.qualityNotice(),
                view.matchingUseSuggested(),
                retakeAllowedAt);
    }

    private static GetAffinitySummaryResult.ConfidenceBand confidenceBand(BigDecimal mean) {
        if (mean.compareTo(CONF_HIGH) >= 0) {
            return GetAffinitySummaryResult.ConfidenceBand.HIGH;
        }
        if (mean.compareTo(CONF_MEDIUM) >= 0) {
            return GetAffinitySummaryResult.ConfidenceBand.MEDIUM;
        }
        return GetAffinitySummaryResult.ConfidenceBand.LOW;
    }

    private static BigDecimal meanConfidence(AffinityConfidence32 confidence) {
        BigDecimal sum = BigDecimal.ZERO;
        for (int d = 1; d <= AffinityConfidence32.DIMENSION_COUNT; d++) {
            sum = sum.add(confidence.valueAt(d));
        }
        return VectorPrecision.toPersisted(
                sum.divide(BigDecimal.valueOf(AffinityConfidence32.DIMENSION_COUNT), VectorPrecision.INTERMEDIATE));
    }

    private static GetAffinitySummaryResult.SummarySection section(String id, String title, String body) {
        return new GetAffinitySummaryResult.SummarySection(id, title, body);
    }

    private enum BandTheme {
        CURIOSITY,
        SOCIAL,
        PLANNING,
        INTENSITY,
        DEPTH
    }

    private enum Pole {
        HIGH,
        BALANCED,
        LOW
    }

    private static Pole pole(BigDecimal value) {
        if (value.compareTo(HIGH_THRESHOLD) >= 0) {
            return Pole.HIGH;
        }
        if (value.compareTo(LOW_THRESHOLD) <= 0) {
            return Pole.LOW;
        }
        return Pole.BALANCED;
    }

    private static String bandText(BigDecimal value, boolean arabic, BandTheme theme) {
        Pole pole = pole(value);
        return switch (theme) {
            case CURIOSITY ->
                switch (pole) {
                    case HIGH ->
                        arabic
                                ? "غالبًا تفضّل استكشاف أفكار جديدة وغير مألوفة في المحادثة."
                                : "You often prefer exploring unfamiliar or imaginative ideas in conversation.";
                    case LOW ->
                        arabic
                                ? "غالبًا تفضّل مواضيع واضحة ومألوفة بدل الالتفاف حول أفكار معقدة."
                                : "You often prefer familiar, concrete topics over open-ended complexity.";
                    case BALANCED ->
                        arabic
                                ? "تميل إلى مزيج من الفضول والوضوح حسب سياق المحادثة."
                                : "You tend to balance curiosity with clarity depending on the conversation.";
                };
            case SOCIAL ->
                switch (pole) {
                    case HIGH ->
                        arabic
                                ? "غالبًا تنشطك المحادثات الجماعية والتبادل السريع."
                                : "You are often energised by lively exchange and social back-and-forth.";
                    case LOW ->
                        arabic
                                ? "غالبًا تفضّل إيقاعًا أهدأ ومساحة أكبر للتفكير."
                                : "You often prefer a calmer pace with more room to think.";
                    case BALANCED ->
                        arabic
                                ? "تتأقلم مع مستويات مختلفة من التفاعل الاجتماعي."
                                : "You adapt comfortably across different levels of social energy.";
                };
            case PLANNING ->
                switch (pole) {
                    case HIGH ->
                        arabic
                                ? "غالبًا تفضّل هيكلًا واضحًا ومتابعة منظمة للنقاش."
                                : "You often prefer clear structure and organised follow-through in discussion.";
                    case LOW ->
                        arabic
                                ? "غالبًا ترتاح للارتجال والمرونة أكثر من الخطط الصارمة."
                                : "You often prefer flexibility and improvisation over rigid plans.";
                    case BALANCED ->
                        arabic
                                ? "تمزج بين التخطيط والمرونة حسب الموقف."
                                : "You mix planning and flexibility depending on the situation.";
                };
            case INTENSITY ->
                switch (pole) {
                    case HIGH ->
                        arabic
                                ? "غالبًا ترحّب بنقاشات أقوى وأكثر حماسة."
                                : "You often welcome higher-energy, more spirited discussion.";
                    case LOW ->
                        arabic
                                ? "غالبًا تفضّل نبرة ألطف وأقل تصعيدًا."
                                : "You often prefer a gentler tone with less escalation.";
                    case BALANCED ->
                        arabic
                                ? "ترتاح لشدة متوسطة يمكن ضبطها مع الطرف الآخر."
                                : "You are comfortable with moderate intensity that can be tuned with a partner.";
                };
            case DEPTH ->
                switch (pole) {
                    case HIGH ->
                        arabic
                                ? "غالبًا تبحث عن عمق وتعقيد أكبر في الموضوع."
                                : "You often look for greater depth and complexity in topics.";
                    case LOW ->
                        arabic
                                ? "غالبًا تفضّل مناقشات أخف وأقرب إلى الحياة اليومية."
                                : "You often prefer lighter, more everyday discussion.";
                    case BALANCED ->
                        arabic
                                ? "تنتقل بين العمق والبساطة بحسب اهتمامكما المشترك."
                                : "You move between depth and simplicity based on shared interest.";
                };
        };
    }

    /** Rejects wording that would imply clinical or diagnostic claims (defensive check). */
    public static boolean containsProhibitedClinicalClaim(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String lower =
                text.toLowerCase(Locale.ROOT).replace("does not diagnose", "").replace("not a diagnosis", "");
        return lower.contains("diagnos")
                || lower.contains("disorder")
                || lower.contains("clinical depression")
                || lower.contains("personality disorder")
                || lower.contains("iq test")
                || lower.contains("تشخيص")
                || lower.contains("اضطراب");
    }
}
