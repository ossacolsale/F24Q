"""Corpus deterministico. Nessun identificatore rappresenta un contribuente reale."""

from copy import deepcopy
from random import Random


def cases() -> list[dict]:
    corpus = []
    for profile in ("minimo", "tipico", "massimo"):
        for count in (1, 2, 5, 10):
            for variant in range(9):
                data = {
                    "schemaVersion": 0,
                    "contribuente": {"codiceFiscale": "AAAAAA00A00A000A"},
                    "righe": [],
                    "saldoFinaleCentesimi": 0,
                    "provenienza": {"tipo": "sintetica", "attendibilita": "nessuna"},
                }
                if profile != "minimo":
                    data["contribuente"].update(nome="ESEMPIO", cognome="SINTETICO")
                    data["identificativoOperazione"] = f"00000000000000000{variant:03}"
                    data["dataVersamento"] = "2026-12-16"
                if profile == "massimo":
                    data["contribuente"].update(
                        denominazione="SOCIETÀ DI PROVA È - " + "À" * 80,
                        comuneNascita="LOCALITÀ SINTETICA",
                        provinciaNascita="XX",
                        dataNascita="1980-01-01",
                        sesso="M",
                    )
                    data["coobbligato"] = {
                        "codiceFiscale": "BBBBBB00B00B000B",
                        "codiceIdentificativo": "07",
                    }
                    data["codiceUfficio"] = "000"
                    data["codiceAtto"] = "00000000001"
                    data["provenienza"]["nota"] = "SOLO TEST - " + "è" * 100
                for index in range(count):
                    section = ("ER", "RG", "EL")[(index + variant) % 3]
                    row = {
                        "sezione": section,
                        "codiceTributo": {"ER": "4001", "RG": "3801", "EL": "3918"}[section],
                        "annoRiferimento": "2025",
                    }
                    if section != "ER":
                        row["codiceEnte"] = "01" if section == "RG" else "H501"
                    if profile != "minimo":
                        row["rateazioneMeseRif"] = "0101"
                    if section == "EL" and profile != "minimo":
                        row.update(
                            ravv=bool(variant % 2),
                            immobVariati=bool(variant % 3),
                            acconto=True,
                            saldo=True,
                            numeroImmobili=999 if profile == "massimo" else 1,
                            detrazioneCentesimi=20000,
                        )
                    amount = (99_999_999_999 if profile == "massimo" else 12345) + variant
                    # Un credito richiede almeno un rigo a debito; saldo zero incluso.
                    credit = index % 2 == 1 and variant % 3 == 0
                    row["creditoCentesimi" if credit else "debitoCentesimi"] = (
                        0 if variant == 8 else amount
                    )
                    data["righe"].append(row)
                data["saldoFinaleCentesimi"] = sum(
                    r.get("debitoCentesimi", 0) - r.get("creditoCentesimi", 0)
                    for r in data["righe"]
                )
                corpus.append(
                    {
                        "caseId": f"{profile}-{count:02}-{variant:02}",
                        "profile": profile,
                        "official": False,
                        "data": deepcopy(data),
                    }
                )
    return corpus


def full_cases() -> list[dict]:
    """Dieci righe con tutte le colonne applicabili; stress meccanico, non fiscale."""
    results = []
    for variant in ("piene-ripetute", "piene-diverse", "piene-globali-estesi"):
        random = Random(2403)
        data = {
            "schemaVersion": 0,
            "contribuente": {
                "codiceFiscale": "AAAAAA00A00A000A",
                "cognome": "SINTETICO",
                "nome": "ESEMPIO",
            },
            "identificativoOperazione": "00001234567890123456",
            "righe": [],
            "saldoFinaleCentesimi": 0,
            "provenienza": {"tipo": "sintetica", "attendibilita": "nessuna"},
        }
        for index in range(10):
            # Debito e credito restano esclusivi; tutte le altre colonne sono presenti.
            row = {
                "sezione": "EL",
                "codiceTributo": "9999",
                "codiceEnte": "Z999",
                "annoRiferimento": "2025",
                "rateazioneMeseRif": "9999",
                "ravv": True,
                "immobVariati": True,
                "acconto": True,
                "saldo": True,
                "numeroImmobili": 999,
                "detrazioneCentesimi": 99_999_999,
                "creditoCentesimi" if index == 9 else "debitoCentesimi": 999_999_999,
            }
            if variant != "piene-ripetute":
                row.update(
                    codiceTributo=f"{random.randrange(10000):04}",
                    codiceEnte=random.choice("ABCDEFGHLMPRSTZ") + f"{random.randrange(1000):03}",
                    annoRiferimento=str(random.randrange(2000, 2027)),
                    rateazioneMeseRif=f"{random.randrange(10000):04}",
                    numeroImmobili=random.randrange(100, 1000),
                    detrazioneCentesimi=random.randrange(10_000_000, 100_000_000),
                )
            data["righe"].append(row)
        if variant == "piene-diverse":
            # L'esemplare PDF calibrato ha 18 caselle; gli altri stress restano a 20 cifre.
            data["identificativoOperazione"] = "001234567890123456"
        data["saldoFinaleCentesimi"] = sum(
            r.get("debitoCentesimi", 0) - r.get("creditoCentesimi", 0) for r in data["righe"]
        )
        if variant == "piene-globali-estesi":
            data.update(
                codiceUfficio="001",
                codiceAtto="00000000001",
                dataVersamento="2026-12-16",
                coobbligato={"codiceFiscale": "BBBBBB00B00B000B", "codiceIdentificativo": "07"},
            )
            data["contribuente"].update(
                denominazione="SOCIETÀ DI PROVA " + "À" * 80,
                comuneNascita="LOCALITÀ SINTETICA",
                provinciaNascita="XX",
                dataNascita="1980-01-01",
                sesso="M",
            )
        results.append({"caseId": variant, "official": False, "data": data})
    return results
