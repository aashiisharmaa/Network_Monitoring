# Email and delivery acceptance

Status: **Not performed / not accepted**. This is an acceptance record; it is not proof of email delivery. Never record passwords, tokens or full message contents here.

| Field | Record |
| --- | --- |
| Target environment and application version | Pending |
| Customer representative and test owner | Pending |
| Authorized test recipients and report scope | Pending; confirm through an approved private channel |
| SMTP service, sender and TLS settings | Pending; do not enter credentials here |
| Approved report format, cadence and timezone | Pending |
| Evidence location and access | Pending |

## Proposed acceptance cases

| Case | Check | Expected evidence | Status |
| --- | --- | --- | --- |
| MAIL-01 | In an isolated scope, generate a CAPTURE report with synthetic data and test recipients. | Inspect the captured MIME, subject, recipients, report date and PDF/CSV attachments; verify no email was sent. | Not run |
| MAIL-02 | Check national and circle-specific routing. | Only approved recipients and the correct scope appear in each message. | Not run |
| MAIL-03 | Test a disabled or invalid SMTP configuration in staging. | Sending is rejected without recording a successful delivery. | Not run |
| MAIL-04 | With approved staging configuration and recipients, submit one scoped test message. | Record SMTP/provider acceptance separately from recipient confirmation. | Not run |
| MAIL-05 | Ask each approved recipient to verify arrival and report content. | Record confirmation time and recipient confirmation, without storing sensitive content. | Not run |
| MAIL-06 | Simulate a pre-send failure in an isolated environment. | Failure is visible; retry follows the approved policy and does not send to unrelated recipients. | Not run |
| MAIL-07 | Simulate a lost response after submission in an isolated environment. | Delivery remains UNKNOWN until reconciled with provider evidence; no blind duplicate resend. | Not run |
| MAIL-08 | Check unauthorized company and user access to delivery history and captured MIME. | Access is denied and no cross-company content is disclosed. | Not run |

Record actual result, environment, timestamp, tester, evidence reference, issue owner and retest for each case in the team's approved evidence system. **CAPTURE** means a local message was generated, not delivered. **SMTP ACCEPTED** means provider acceptance, not proof of inbox delivery. Final customer approval remains pending.
