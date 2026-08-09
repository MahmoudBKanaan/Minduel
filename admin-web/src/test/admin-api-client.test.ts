import {AdminApiClient, AdminApiError} from "../api/admin-generated";

describe("typed admin API client", () => {
  it("restores server-provided session permissions and clears unauthorised state", async () => {
    const onUnauthorized = vi.fn();
    const fetchImpl = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            session: {id: "s", roles: ["SECURITY_AUDITOR"]},
            permissions: ["AUDIT_READ"],
          }),
          {status: 200, headers: {"Content-Type": "application/json"}},
        ),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            type: "about:blank",
            title: "Expired",
            status: 401,
            code: "ADMIN_SESSION_EXPIRED",
            correlationId: "c",
          }),
          {status: 401, headers: {"Content-Type": "application/problem+json"}},
        ),
      );
    const client = new AdminApiClient({getAccessToken: () => "opaque", fetchImpl, onUnauthorized});
    const context = await client.currentAdministrator();
    expect(context.permissions).toEqual(["AUDIT_READ"]);
    await expect(client.currentAdministrator()).rejects.toBeInstanceOf(AdminApiError);
    expect(onUnauthorized).toHaveBeenCalledOnce();
  });

  it("sends authoritative audit filters, bearer authentication, and declared purpose", async () => {
    const fetchImpl = vi.fn<typeof fetch>().mockResolvedValue(
      new Response(JSON.stringify([]), {
        status: 200,
        headers: {"Content-Type": "application/json"},
      }),
    );
    const client = new AdminApiClient({
      baseUrl: "/admin/v1",
      getAccessToken: () => "opaque",
      fetchImpl,
    });

    await client.listAuditEvents("incident review", {
      from: "2026-08-01T00:00:00Z",
      to: "2026-08-02T00:00:00Z",
      action: "ADMIN_SESSION_REVOKE",
      limit: 25,
    });

    const [url, init] = fetchImpl.mock.calls[0] ?? [];
    expect(url).toBeInstanceOf(URL);
    const requestUrl = url instanceof URL ? url.href : "";
    expect(requestUrl).toContain("/admin/v1/audit/events?");
    expect(requestUrl).toContain("action=ADMIN_SESSION_REVOKE");
    expect(new Headers(init?.headers).get("Authorization")).toBe("Bearer opaque");
    expect(new Headers(init?.headers).get("X-Admin-Purpose")).toBe("incident review");
  });

  it("posts typed append-only release evidence and maps problem responses", async () => {
    const fetchImpl = vi.fn<typeof fetch>().mockResolvedValue(
      new Response(
        JSON.stringify({
          type: "about:blank",
          title: "Forbidden",
          status: 403,
          code: "ADMIN_FORBIDDEN",
          correlationId: "c",
        }),
        {status: 403, headers: {"Content-Type": "application/problem+json"}},
      ),
    );
    const client = new AdminApiClient({getAccessToken: () => "opaque", fetchImpl});

    await expect(
      client.submitReleaseEvidence("release review", {
        releaseKey: "local-v1",
        evidenceType: "LOCAL_E2E",
        title: "Two-device journey",
        status: "PASSED",
        sourceRef: "evidence/local-e2e.json",
        summary: "Synthetic local acceptance passed.",
        changeReason: "Attach immutable acceptance evidence.",
      }),
    ).rejects.toBeInstanceOf(AdminApiError);
  });
});
