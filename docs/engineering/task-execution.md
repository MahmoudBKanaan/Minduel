# Task Execution and Verification

An agent MUST execute the verification command stated by each task before claiming the task is verified or complete. It MUST use the stated working directory, pinned toolchain, configuration and fixtures; inspection or a prior unrelated result is not a substitute.

Before execution, record the exact command, working directory, source revision, environment, expected result and evidence destination. After execution, record exit code, timestamps, tool versions and the unmodified report path.

An agent MUST NOT claim tests passed, verification succeeded, a release gate passed or a task is complete when the required command was not executed. Permitted factual states include **Tests created**, **NOT RUN**, **Blocked**, and **Implementation complete; verification pending**.

If a controlling instruction forbids execution, obey it, record **NOT RUN** and the reason, and leave verification pending. Never manufacture passing evidence. Unavailable credentials, external systems, approvals or unsafe side effects must be recorded and escalated.

A prior result may be reused only if it identifies identical immutable inputs, command, environment and acceptance criteria and reuse is authorised. Definition of Done and applicable release gates remain unsatisfied while required verification is pending.

