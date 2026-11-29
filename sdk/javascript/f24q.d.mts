export type Address = Partial<Record<'via' | 'civico' | 'dettaglio' | 'frazione' | 'comune' | 'provincia' | 'cap' | 'paese', string>>;

export type F24Row = {
    sezione: 'ER' | 'RG' | 'EL';
    codiceTributo: string;
    codiceEnte?: string;
    annoRiferimento?: string;
    rateazioneMeseRif?: string;
    ravv?: boolean;
    immobVariati?: boolean;
    acconto?: boolean;
    saldo?: boolean;
    numeroImmobili?: bigint;
    detrazioneCentesimi?: bigint;
} & ({debitoCentesimi: bigint; creditoCentesimi?: never} |
     {creditoCentesimi: bigint; debitoCentesimi?: never});

export interface F24Document {
    schemaVersion: 1n;
    contribuente: {
        codiceFiscale: string;
        partitaIva?: string;
        cognome?: string;
        nome?: string;
        denominazione?: string;
        comuneNascita?: string;
        provinciaNascita?: string;
        dataNascita?: string;
        sesso?: 'M' | 'F';
    };
    coobbligato?: {codiceFiscale: string; codiceIdentificativo: string};
    codiceUfficio?: string;
    codiceAtto?: string;
    identificativoOperazione?: string;
    dataVersamento?: string;
    righe: F24Row[];
    saldoFinaleCentesimi: bigint;
    indirizzi?: Partial<Record<'sedeLegale' | 'domicilioFiscale' | 'residenza', Address>>;
    contatti?: Partial<Record<'email' | 'pec' | 'telefono', string>>;
    provenienza?: Partial<Record<'tipo' | 'attendibilita' | 'nota', string>>;
}

export const MAX_QR: 3391;
export function encodeF24Q(document: F24Document): Promise<string>;
export function decodeF24Q(text: string, fileDelimiter?: boolean): Promise<F24Document>;
export function isF24QText(text: string): boolean;
export function parseJSON(text: string): F24Document;
export function toJSON(document: F24Document, pretty?: boolean): string;
export function validate(document: unknown): F24Document;
