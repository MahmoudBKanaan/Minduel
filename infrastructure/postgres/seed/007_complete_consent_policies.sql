-- Complete bilingual policy text used by the local app's consent detail windows.
-- Published as a new immutable version so existing consent evidence remains valid.
BEGIN;

WITH policies(policy_type) AS (
    VALUES ('TERMS'), ('PRIVACY'), ('COMMUNITY_RULES'), ('PROFILING'),
           ('MATCHING_USE'), ('OPTIONAL_ANALYTICS')
)
INSERT INTO minduel.policy_document (
    id, policy_type, version, lifecycle, published_at, effective_at,
    content_hash, created_by, approved_by
)
SELECT md5('minduel-local-policy:' || policy_type || ':local-2.0.0')::uuid,
       policy_type, 'local-2.0.0', 'PUBLISHED',
       '2026-09-01T00:00:00Z', '2026-09-01T00:00:00Z',
       encode(digest('minduel-local-policy:' || policy_type || ':local-2.0.0', 'sha256'), 'hex'),
       '00000000-0000-4000-8000-000000000001'::uuid,
       '00000000-0000-4000-8000-000000000002'::uuid
FROM policies
ON CONFLICT (policy_type, version) DO NOTHING;

WITH localisations(policy_type, language, title, body) AS (
    VALUES
    ('TERMS', 'en', 'Terms of Service', $policy$
1. Agreement and eligibility
By creating or using a Minduel account, you agree to these Terms. You must be at least 18 years old and legally eligible to use the service where you live. You must provide accurate registration information and keep access credentials secure.

2. The service
Minduel provides affinity assessment, opponent matching, live conversation and competition features. Availability may change for safety, maintenance, legal, or operational reasons. Scores, progression and eligibility are calculated by the authoritative server; manipulating clients, traffic, timing, scoring or identity is prohibited.

3. Acceptable use
Use the service lawfully and respectfully. Do not harass, threaten, impersonate, exploit, discriminate against, defraud or endanger another person. Do not upload malware, probe security controls, automate abuse, evade sanctions, create deceptive accounts, or interfere with another participant's experience.

4. Live sessions and content
You remain responsible for what you say or submit. Do not disclose another person's private information or share illegal or infringing material. Live audio is used only for the session features described in the app; local device permission is required before the microphone can be used.

5. Enforcement
Minduel may restrict features, suspend or close accounts, invalidate results and preserve evidence when reasonably necessary to enforce these Terms, the Community Rules, or law. Reports and appeals are reviewed through the applicable safety process.

6. Account closure and service changes
You may request account deletion through the available privacy controls. Some records may be retained when required for security, dispute resolution, legal compliance or the protection of other users. Material policy changes are versioned and may require renewed acceptance.

7. Contact
Questions about these Terms can be submitted through Minduel support. The version and publication time shown by the service identify the Terms you accepted.
$policy$),
    ('TERMS', 'ar', 'شروط الخدمة', $policy$
1. الاتفاق والأهلية
بإنشاء حساب مايندول أو استخدامه فإنك توافق على هذه الشروط. يجب أن يكون عمرك 18 عاماً على الأقل وأن تكون مؤهلاً قانونياً لاستخدام الخدمة في مكان إقامتك. يجب تقديم معلومات تسجيل صحيحة والحفاظ على بيانات الدخول آمنة.

2. الخدمة
توفر مايندول تقييم التقارب ومطابقة المنافسين والمحادثات المباشرة وميزات المنافسة. قد يتغير التوفر لأسباب تتعلق بالسلامة أو الصيانة أو القانون أو التشغيل. يحسب الخادم المعتمد النتائج والتقدم والأهلية، ويحظر التلاعب بالتطبيق أو حركة البيانات أو التوقيت أو النتائج أو الهوية.

3. الاستخدام المقبول
استخدم الخدمة بصورة قانونية ومحترمة. لا تضايق أو تهدد أو تنتحل شخصية أو تستغل أو تميز ضد أو تحتال على أو تعرض أي شخص للخطر. ويحظر رفع البرمجيات الضارة أو اختبار ضوابط الأمان أو أتمتة الإساءة أو التحايل على العقوبات أو إنشاء حسابات خادعة أو تعطيل تجربة الآخرين.

4. الجلسات المباشرة والمحتوى
تظل مسؤولاً عما تقوله أو ترسله. لا تفصح عن معلومات خاصة بالآخرين ولا تشارك مواد غير قانونية أو منتهكة للحقوق. يستخدم الصوت المباشر فقط لميزات الجلسة الموضحة في التطبيق، ويلزم إذن الجهاز قبل استخدام الميكروفون.

5. الإنفاذ
يجوز لمايندول تقييد الميزات أو تعليق الحسابات أو إغلاقها أو إلغاء النتائج أو حفظ الأدلة عند الحاجة المعقولة لتطبيق هذه الشروط أو قواعد المجتمع أو القانون. تتم مراجعة البلاغات والطعون عبر إجراءات السلامة المعمول بها.

6. إغلاق الحساب وتغييرات الخدمة
يمكنك طلب حذف الحساب من ضوابط الخصوصية المتاحة. قد تحتفظ مايندول ببعض السجلات عند الحاجة للأمن أو تسوية النزاعات أو الامتثال القانوني أو حماية المستخدمين. يتم إصدار التغييرات الجوهرية في نسخ جديدة وقد تتطلب موافقة متجددة.

7. التواصل
يمكن إرسال الأسئلة حول الشروط إلى دعم مايندول. يحدد رقم الإصدار ووقت النشر الظاهران في الخدمة الشروط التي وافقت عليها.
$policy$),
    ('PRIVACY', 'en', 'Privacy Notice', $policy$
1. Data we use
Minduel processes account and device identifiers, language and profile settings, consent records, assessment responses and derived affinity vectors, matching and competition events, safety reports, support records and security telemetry. Optional product analytics is collected only when separately selected.

2. Why we use it
We use required data to create and secure accounts, provide assessment and affinity matching, operate live sessions, calculate authoritative results, prevent abuse, respond to support and privacy requests, and comply with legal duties. We use optional analytics to understand feature reliability and product usage.

3. Sharing and access
Access is limited by role and purpose. Data may be handled by contracted infrastructure providers needed to deliver the service, or disclosed when lawfully required. Minduel does not sell assessment answers or affinity profiles.

4. Retention and protection
Records are retained only for defined operational, safety, audit and legal periods, then deleted or anonymised where applicable. Security controls include authenticated access, encryption in transit, restricted administrative workflows and audit records.

5. Your choices and rights
You may review settings, withdraw optional analytics, request access or export, correct supported profile fields, and request deletion. Withdrawing or refusing data that is necessary for affinity profiling and matching means the core matching service cannot continue. Legal exceptions may delay or limit a request and will be recorded.

6. Policy versions
The service records the policy version, language, decision, time and source of each consent. Material changes are published as a new version and required changes prompt renewed acceptance.
$policy$),
    ('PRIVACY', 'ar', 'إشعار الخصوصية', $policy$
1. البيانات التي نستخدمها
تعالج مايندول معرفات الحساب والجهاز واللغة وإعدادات الملف وسجلات الموافقة وإجابات التقييم ومتجهات التقارب المشتقة وأحداث المطابقة والمنافسة وبلاغات السلامة وسجلات الدعم وبيانات الأمان. لا تجمع تحليلات المنتج الاختيارية إلا عند اختيارها بشكل منفصل.

2. أغراض الاستخدام
نستخدم البيانات المطلوبة لإنشاء الحسابات وتأمينها وتقديم التقييم ومطابقة التقارب وتشغيل الجلسات المباشرة وحساب النتائج المعتمدة ومنع الإساءة والاستجابة لطلبات الدعم والخصوصية والامتثال للواجبات القانونية. وتستخدم التحليلات الاختيارية لفهم موثوقية الميزات واستخدام المنتج.

3. المشاركة والوصول
يقتصر الوصول حسب الدور والغرض. قد تعالج البيانات جهات البنية التحتية المتعاقدة اللازمة لتقديم الخدمة أو تفصح عنها مايندول عند وجود طلب قانوني. لا تبيع مايندول إجابات التقييم أو ملفات التقارب.

4. الاحتفاظ والحماية
يتم الاحتفاظ بالسجلات للفترات التشغيلية والأمنية والتدقيقية والقانونية المحددة فقط ثم تحذف أو تزال هويتها عند انطباق ذلك. تشمل الضوابط المصادقة والتشفير أثناء النقل وإجراءات الإدارة المقيدة وسجلات التدقيق.

5. خياراتك وحقوقك
يمكنك مراجعة الإعدادات وسحب التحليلات الاختيارية وطلب الوصول أو التصدير وتصحيح حقول الملف المدعومة وطلب الحذف. رفض البيانات اللازمة لتحليل التقارب والمطابقة أو سحبها يعني تعذر استمرار خدمة المطابقة الأساسية. قد تؤخر الاستثناءات القانونية الطلب أو تحد منه ويتم تسجيلها.

6. إصدارات السياسة
تسجل الخدمة إصدار السياسة واللغة والقرار والوقت ومصدر كل موافقة. تنشر التغييرات الجوهرية كإصدار جديد وتطلب التغييرات الإلزامية موافقة متجددة.
$policy$),
    ('COMMUNITY_RULES', 'en', 'Community Rules', $policy$
1. Respect people: debate ideas without insults, threats, hate, harassment, sexual misconduct or targeted humiliation.

2. Protect privacy and safety: do not reveal private information, pressure another participant to move off-platform, or encourage dangerous or illegal conduct. Use reporting tools when safety is at risk.

3. Compete fairly: participate as yourself, follow turn and scoring rules, and do not coordinate answers, manipulate connections, exploit defects, use automation, or retaliate over a result.

4. Keep content appropriate: do not share unlawful, deceptive, infringing, graphic or exploitative material. A disagreement is not permission to abuse another person.

5. Enforcement and appeals: Minduel may stop a session, limit matching, invalidate a score, preserve relevant evidence or apply an account sanction. You may use the available appeal process; false or retaliatory reports are themselves prohibited.
$policy$),
    ('COMMUNITY_RULES', 'ar', 'قواعد المجتمع', $policy$
1. احترم الأشخاص: ناقش الأفكار من دون إهانات أو تهديدات أو كراهية أو مضايقة أو سلوك جنسي مسيء أو إذلال موجه.

2. احم الخصوصية والسلامة: لا تكشف معلومات خاصة ولا تضغط على مشارك للانتقال خارج المنصة ولا تشجع سلوكاً خطراً أو غير قانوني. استخدم أدوات الإبلاغ عند وجود خطر على السلامة.

3. نافس بعدل: شارك بهويتك واتبع قواعد الأدوار والتقييم ولا تنسق الإجابات أو تتلاعب بالاتصال أو تستغل العيوب أو تستخدم الأتمتة أو تنتقم بسبب نتيجة.

4. حافظ على ملاءمة المحتوى: لا تشارك مواد غير قانونية أو خادعة أو منتهكة للحقوق أو صادمة أو استغلالية. الاختلاف لا يبرر الإساءة إلى الآخرين.

5. الإنفاذ والطعون: يجوز لمايندول إيقاف جلسة أو تقييد المطابقة أو إلغاء نتيجة أو حفظ الأدلة ذات الصلة أو فرض عقوبة على الحساب. يمكنك استخدام إجراء الطعن المتاح، كما تحظر البلاغات الكاذبة أو الانتقامية.
$policy$),
    ('PROFILING', 'en', 'Affinity Profiling', $policy$
Affinity Profiling is required to use Minduel's core matching experience. Your assessment answers are processed to calculate a multidimensional Affinity Vector describing conversation and competition preferences. The profile is non-diagnostic: it is not a medical, psychological, employment, credit or legal assessment. The vector and its version are stored with quality and language provenance so the service can explain which assessment produced it. Raw answers are access-restricted and are not included in optional product analytics. You can request deletion subject to applicable retention duties. If this required consent is withdrawn, profiling-dependent assessment and live matching remain unavailable until current consent is accepted again.
$policy$),
    ('PROFILING', 'ar', 'تحليل التقارب', $policy$
تحليل التقارب مطلوب لاستخدام تجربة المطابقة الأساسية في مايندول. تتم معالجة إجابات التقييم لحساب متجه تقارب متعدد الأبعاد يصف تفضيلات المحادثة والمنافسة. هذا الملف غير تشخيصي ولا يمثل تقييماً طبياً أو نفسياً أو وظيفياً أو ائتمانياً أو قانونياً. يحفظ المتجه وإصداره مع بيانات الجودة واللغة لتحديد التقييم الذي أنشأه. تخضع الإجابات الخام لقيود الوصول ولا تدخل في تحليلات المنتج الاختيارية. يمكنك طلب الحذف مع مراعاة واجبات الاحتفاظ المطبقة. إذا سحبت هذه الموافقة المطلوبة فلن تتوفر ميزات التقييم والمطابقة المباشرة المعتمدة على التحليل حتى تقبل الموافقة الحالية من جديد.
$policy$),
    ('MATCHING_USE', 'en', 'Affinity Matching', $policy$
Affinity Matching is required to use Minduel's core opponent-matching experience. The service compares your current Affinity Vector with eligible participants to rank compatible opponents while also applying language, safety, exclusion, availability and fairness rules. Compatibility is a recommendation signal, not a guarantee about another person or the outcome of a conversation. Other participants do not receive your raw assessment answers. Matching decisions and their policy/model versions may be logged for safety, reliability and audit. If this required consent is withdrawn, affinity-based and random live matching remain unavailable until current consent is accepted again.
$policy$),
    ('MATCHING_USE', 'ar', 'مطابقة التقارب', $policy$
مطابقة التقارب مطلوبة لاستخدام تجربة مطابقة المنافسين الأساسية في مايندول. تقارن الخدمة متجه التقارب الحالي لديك بالمشاركين المؤهلين لترتيب المنافسين المتوافقين مع تطبيق قواعد اللغة والسلامة والاستبعاد والتوفر والعدالة. التوافق إشارة توصية وليس ضماناً بشأن شخص آخر أو نتيجة المحادثة. لا يتلقى المشاركون الآخرون إجابات تقييمك الخام. قد تسجل قرارات المطابقة وإصدارات السياسة والنموذج لأغراض السلامة والموثوقية والتدقيق. إذا سحبت هذه الموافقة المطلوبة فلن تتوفر المطابقة المباشرة القائمة على التقارب أو المطابقة العشوائية حتى تقبل الموافقة الحالية من جديد.
$policy$),
    ('OPTIONAL_ANALYTICS', 'en', 'Optional Product Analytics', $policy$
This consent is optional and is off unless you select it. When enabled, Minduel may collect minimised events such as screen or feature use, app version, device category, performance timing, crashes and coarse success or failure outcomes. Product analytics does not include raw assessment answers, private profile fields, report narratives, message or live-audio content, precise location, contact lists or advertising identifiers. Analytics is used to diagnose reliability and improve product design, with restricted access and defined retention. Refusing or withdrawing this consent does not block account creation, assessment, matching or live sessions. You can change this preference in Privacy settings; withdrawal applies to future collection and does not invalidate lawful processing already completed.
$policy$),
    ('OPTIONAL_ANALYTICS', 'ar', 'تحليلات المنتج الاختيارية', $policy$
هذه الموافقة اختيارية وتظل معطلة ما لم تحددها. عند تفعيلها قد تجمع مايندول أحداثاً محدودة مثل استخدام الشاشة أو الميزة وإصدار التطبيق وفئة الجهاز وتوقيت الأداء والأعطال والنتائج العامة للنجاح أو الفشل. لا تشمل التحليلات إجابات التقييم الخام أو حقول الملف الخاصة أو نصوص البلاغات أو محتوى الرسائل أو الصوت المباشر أو الموقع الدقيق أو جهات الاتصال أو معرفات الإعلانات. تستخدم التحليلات لتشخيص الموثوقية وتحسين تصميم المنتج مع وصول مقيد وفترة احتفاظ محددة. لا يؤدي الرفض أو السحب إلى منع إنشاء الحساب أو التقييم أو المطابقة أو الجلسات المباشرة. يمكنك تغيير التفضيل في إعدادات الخصوصية، ويطبق السحب على الجمع المستقبلي ولا يبطل المعالجة القانونية المكتملة سابقاً.
$policy$)
)
INSERT INTO minduel.policy_localisation (
    id, policy_document_id, language, title, body, body_hash
)
SELECT md5('minduel-local-policy-localisation:' || localisation.policy_type || ':local-2.0.0:' || localisation.language)::uuid,
       document.id, localisation.language, localisation.title, btrim(localisation.body),
       encode(digest(btrim(localisation.body), 'sha256'), 'hex')
FROM localisations localisation
JOIN minduel.policy_document document
  ON document.policy_type=localisation.policy_type AND document.version='local-2.0.0'
ON CONFLICT (policy_document_id, language) DO UPDATE
SET title=EXCLUDED.title, body=EXCLUDED.body, body_hash=EXCLUDED.body_hash;

UPDATE minduel.policy_document
   SET lifecycle='SUPERSEDED'
 WHERE policy_type IN ('TERMS', 'PRIVACY', 'COMMUNITY_RULES', 'PROFILING', 'MATCHING_USE', 'OPTIONAL_ANALYTICS')
   AND version <> 'local-2.0.0'
   AND lifecycle='PUBLISHED';

UPDATE minduel.policy_document
   SET lifecycle='PUBLISHED', published_at='2026-09-01T00:00:00Z', effective_at='2026-09-01T00:00:00Z'
 WHERE version='local-2.0.0'
   AND policy_type IN ('TERMS', 'PRIVACY', 'COMMUNITY_RULES', 'PROFILING', 'MATCHING_USE', 'OPTIONAL_ANALYTICS');

COMMIT;
