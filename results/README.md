# Recorded runs

This directory holds the records of the runs behind the thesis
*Software Product Line Testing with Transition Models*.

## In the repository

Records of the static analysis study (thesis Chapter 7):

| Directory | Content |
|--|--|
| `phid-dimacs/` | Static analysis on the eight models, feature model formula from the DIMACS files; timing of the analysis and of the product-by-product check |
| `phid-dimacs-2026-10-03/` | The same run as recorded on 3 October 2026 |
| `phid-engine/` | Static analysis with the feature model formula taken from the engine's earlier clauses |
| `phid-dimacs-accents/` | Hockerty Shirts with the feature Accents mandatory |
| `rq2-natural/` | Test generation on the affected and the unaffected products of Hockerty Shirts; the run without the validation |
| `night-2026-10-09-svia11/`, `morning-2026-10-09-tesla11/` | Product-by-product check with 11 repetitions, syngo.via and Tesla |

## Not in the repository

The runs of the event-based evaluation are too large for the repository.
They are kept outside it; `checksums/` lists every file of each run with its
SHA-256 checksum (`gzip -dc checksums/<run>.sha256.gz`).

| Run | Files | Size |
|--|--|--|
| `v3-full-20261127` | 166,335 | 10,546 MB |
| `v3-rq2` | 57,655 | 1,957 MB |
| `v3-rehearsal-20261125` | 7,913 | 216 MB |
| `v3-rehearsal2-20261125` | 8,323 | 303 MB |
| `v3-monitor` | 18 | 1 MB |
