# Result reference

`VendIdVerify.Contract` hands back one `VendIdVerify.Result`. It arrives when the person taps „Done" on the SDK's last
screen, or at once for a missing key.

## Results

| Result | When | What your app should do |
|---|---|---|
| `Verified(verdicts)` | code strip read, chip read, signature `VALID`, face not `NO_MATCH`, liveness passed or off | Accept the identity. For 18+ goods also require `verdicts.adult == true` |
| `NotVerified(verdicts)` | the run finished but a check did not pass | Do not accept. Show which check failed (table below); offer another try |
| `Cancelled` | Back on the SDK's start page, or the screen closed without „Done" | Nothing happened; offer to start again |
| `Failed(reason)` | the run could not finish | See the codes below |

## `Failed.reason`

| Reason | Cause | What to do |
|---|---|---|
| `missing_api_key` (`VendIdVerify.MISSING_API_KEY`) | `Request.apiKey` was blank; no screen opened | Show „VendID API key missing. Set VENDID_API_KEY in local.properties or as an environment variable." Fix the build |
| `engine_error:<ExceptionName>` | the SDK's check engine failed | Log it, offer „Try again"; if it repeats, report it with the name |
| any other text | a verification-link run (`linkToken`) could not finish (link not valid, result not sent); a text for people | Show it as it is; do not parse it |

## `Verdicts`

| Field | Value | What to do |
|---|---|---|
| `codeStripRead` | `false` | The run stopped before the code strip was read |
| `chipRead` | `false` | No chip read: phone without NFC (code strip only) or the chip step ended. Not enough for identity |
| `signature` | `VALID` | The chip's data is signed by the issuing state |
| | `INVALID` | Signature does not match: treat the document as not genuine |
| | `UNKNOWN` | Could not be checked (issuing state's certificate not known): not verified; ask for another document or a manual check |
| | `NOT_READ` | Chip not read |
| `face` | `MATCHED` | Live face matches the chip photo |
| | `NO_MATCH` | Not the document's holder, or a bad face capture: offer one retry, then refuse |
| | `NOT_CHECKED` | No face step ran (no face model, or the run ended before it) |
| `liveness` | `"passed"` | Head turn done |
| | `"failed"` / `"timeout"` | Not done: offer a retry |
| | `null` | Head turn switched off (`liveness = Choice(false)`) |
| `adult` | `true` / `false` | 18+ from the chip's (else the code strip's) birth date |
| | `null` | Not known: treat as not 18+ |
| `reason` | text or `null` | Why the run did not finish, in the run's language. Show it; never parse it |

No personal data comes back: no name, number, dates or photo.
