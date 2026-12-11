# Privacy: what stays on the phone, what is counted

## Stays on the phone

- The chip's data and photo, the chip's signature check, the face match and the head turn.
- With Phone · GPU or Phone · CPU: the camera frames and the code strip.
- Nothing is kept after the run: the SDK forgets the chip data, photo and frames when its screens close.
- Your app gets the verdicts only (`docs/results.md`): no name, number, dates or photo.

## Leaves the phone

| What | To | When |
|---|---|---|
| The code-strip band of camera frames | `https://api.vend-id.com/v1/mrz` (EU), read in memory and dropped | only with the Cloud reader |
| The on-device models (download) | VendID's model host | first use of Phone · GPU or Phone · CPU, once |
| One anonymous count event per run | `https://api.vend-id.com/v1/scans`, with your key | after every run |

## The count event

Sent: a random run id (not derived from the document or the phone), time, outcome (`verified`, `not_verified`,
`failed`, `cancelled`), reader (`gpu`, `cpu`, `cloud`), step reached, result per step (code strip, chip, face, head
turn), the signature verdict, a short reason code, timings per step, document type (`TD1` ID card / `TD3` passport),
chip transport (`phone` / `usb`), how often the card was lost during the chip read, verification link yes/no, phone
model, SDK version.

Never sent: name, document number, dates, issuing state or nationality, images, code-strip text, chip data, the face
score, any text shown to the person. The server refuses an event with any other field.

Offline: events wait in a small app-private file (at most 500, oldest dropped first) and are sent with the next run. The
count never delays the result to your app. If the file cannot be written, the SDK logs it and shows a short notice
(„VendID: couldn't save the scan record"); your app still gets its result.
