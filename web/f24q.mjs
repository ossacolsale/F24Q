/** Modulo F24Q per browser e Node.js. Gli interi del documento sono bigint. */
export {
    encodeQR as encodeF24Q,
    decodeQR as decodeF24Q,
    isF24QText,
    parseJSON,
    toJSON,
    validate,
    MAX_QR,
} from './protocol.mjs';
