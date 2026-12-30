# Synthetic demonstration data

**All records in this folder are fictional.** They contain no real children, no real
guardians and no real contact details. Names end in "Demo". Every email uses
`example.com`, which cannot receive mail. Phone numbers use the `+2547000000xx`
range and are placeholders.

## What is here

| File | Purpose |
|---|---|
| `synthetic-learners.csv` | 10 fictional learners for the school-admin **Import Students** flow (`/school/import`). Columns match the template the app downloads. |

## How to use it

1. Start the backend and frontend in the `dev` profile (see the root `README.md`).
2. Sign in as a school administrator.
3. Open **Import Learners** and upload `synthetic-learners.csv`.
4. The result panel shows the one-time learner and guardian passwords. Copy them
   for the demonstration; they are shown once.

## Rules

- Never replace this file with real learner data.
- Never upload this data to an internet-facing host unless that host is a private
  demonstration environment.
- The claimed "28 CSV / 5,787 learners" corpus is **not** in this repository. This
  folder does not stand in for it and must not be described as such.
