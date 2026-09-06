import { useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { api } from "@/lib/api";
import { one } from "@/lib/result";
import { dateTime } from "@/lib/format";
import { Button, Card, Field, Skeleton, TextField, Toast, useToast } from "@/components/ui";

/**
 * Licenses: current plan, offline license validation, and issuance/activation for
 * administrators — the frontend face of the com.none.erp.licensing module.
 */
export function LicensesScreen() {
  const [toast, setToast, clearToast] = useToast();

  const current = useQuery({
    queryKey: ["license-current"],
    queryFn: async () => one(await api.GET("/api/v1/licenses/current")),
  });

  const plan = current.data as { planCode?: string; planName?: string; gracePeriodDays?: number; expiresAt?: string | null; features?: Record<string, number> } | undefined;

  return (
    <div className="mx-auto w-full max-w-[1100px] px-6 py-6">
      <header className="mb-6">
        <h1 className="text-[26px] font-bold tracking-tight">Licensing</h1>
        <p className="mt-0.5 text-[13px] text-secondary">
          Offline license keys for this organization and its devices
        </p>
      </header>

      {current.isPending ? (
        <Skeleton className="h-40 rounded-apple-lg" />
      ) : current.isError ? (
        <Card>
          <p className="py-4 text-[13px] text-secondary">Could not load the current plan: {String(current.error)}</p>
        </Card>
      ) : (
        <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
          <Card title="Current plan">
            <div className="pt-1">
              <p className="text-[28px] font-semibold tracking-tight">{plan?.planName ?? "—"}</p>
              <p className="mt-1 text-[12px] text-secondary">
                Plan code {plan?.planCode ?? "—"} · Grace period {plan?.gracePeriodDays ?? 0} days
                {plan?.expiresAt ? ` · Expires ${dateTime(plan.expiresAt)}` : " · Perpetual"}
              </p>
              {plan?.features && Object.keys(plan.features).length > 0 && (
                <ul className="mt-4 divide-y divide-line">
                  {Object.entries(plan.features).map(([feature, quota]) => (
                    <li key={feature} className="flex justify-between py-2 text-[13px]">
                      <span className="font-mono text-[12px]">{feature}</span>
                      <span className="tabular text-secondary">{quota === null ? "Unlimited" : quota}</span>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </Card>

          <div className="space-y-5">
            <IssueLicenseCard onDone={setToast} />
            <ValidateLicenseCard onDone={setToast} />
          </div>
        </div>
      )}

      <Toast message={toast} onDone={clearToast} />
    </div>
  );
}

function IssueLicenseCard({ onDone }: { onDone: (message: string) => void }) {
  const [hardwareFingerprint, setHardwareFingerprint] = useState("");
  const [issuedKey, setIssuedKey] = useState<string | null>(null);

  const issue = useMutation({
    mutationFn: async () => {
      const response = (await one(
        await api.POST("/api/v1/licenses", { body: { hardwareFingerprint } }),
      )) as { licenseKey?: string };
      setIssuedKey(response.licenseKey ?? null);
    },
    onSuccess: () => onDone("License issued"),
  });

  return (
    <Card title="Issue a license">
      <div className="space-y-3 pt-1">
        <Field label="Hardware fingerprint">
          <TextField
            value={hardwareFingerprint}
            onChange={(event) => setHardwareFingerprint(event.target.value)}
            placeholder="e.g. POS-STORE5-TERMINAL-2"
          />
        </Field>
        <Button
          variant="primary"
          disabled={!hardwareFingerprint || issue.isPending}
          onClick={() => issue.mutate()}
        >
          {issue.isPending ? "Issuing…" : "Issue license"}
        </Button>
        {issuedKey && (
          <div className="rounded-apple border border-line bg-recessed p-3">
            <p className="mb-1 text-[11px] font-medium uppercase tracking-wide text-tertiary">
              Signed license key — deliver to the device
            </p>
            <p className="break-all font-mono text-[11px] leading-relaxed">{issuedKey}</p>
          </div>
        )}
        {issue.isError && <p className="text-[12px] text-secondary">{String(issue.error)}</p>}
      </div>
    </Card>
  );
}

function ValidateLicenseCard({ onDone }: { onDone: (message: string) => void }) {
  const [licenseKey, setLicenseKey] = useState("");
  const [result, setResult] = useState<{ valid: boolean; reason?: string; planCode?: string } | null>(null);

  const validate = useMutation({
    mutationFn: async () => {
      const response = (await one(
        await api.POST("/api/v1/licenses/validate", { body: { licenseKey } }),
      )) as { valid: boolean; reason?: string; planCode?: string };
      setResult(response);
    },
    onSuccess: () => onDone("License validated"),
  });

  return (
    <Card title="Validate a license key">
      <div className="space-y-3 pt-1">
        <Field label="License key">
          <TextField
            value={licenseKey}
            onChange={(event) => setLicenseKey(event.target.value)}
            placeholder="Paste the signed key"
          />
        </Field>
        <Button variant="secondary" disabled={!licenseKey || validate.isPending} onClick={() => validate.mutate()}>
          {validate.isPending ? "Validating…" : "Validate"}
        </Button>
        {result && (
          <div className="rounded-apple border border-line bg-recessed p-3 text-[13px]">
            {result.valid ? (
              <>
                <p className="font-medium">Valid license</p>
                {result.planCode && <p className="text-[12px] text-secondary">Plan {result.planCode}</p>}
              </>
            ) : (
              <p className="text-secondary">{result.reason ?? "Invalid license"}</p>
            )}
          </div>
        )}
        {validate.isError && <p className="text-[12px] text-secondary">{String(validate.error)}</p>}
      </div>
    </Card>
  );
}
