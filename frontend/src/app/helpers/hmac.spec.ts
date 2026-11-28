import { hmacSha256Hex, sha256 } from './hmac';

describe('hmacSha256Hex', () => {
  it('coincide con los vectores de prueba oficiales (RFC 4231)', () => {
    expect(hmacSha256Hex('Jefe', 'what do ya want for nothing?'))
      .toBe('5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843');
  });

  it('sha256 de "abc"', () => {
    const hex = Array.from(sha256(new TextEncoder().encode('abc')), b => b.toString(16).padStart(2, '0')).join('');
    expect(hex).toBe('ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad');
  });

  it('coincide con crypto.subtle con claves y textos largos', async () => {
    const clave = 'k'.repeat(100);
    const texto = '12:1767225600000:' + 'x'.repeat(200);
    const enc = new TextEncoder();
    const llave = await crypto.subtle.importKey('raw', enc.encode(clave), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
    const firma = new Uint8Array(await crypto.subtle.sign('HMAC', llave, enc.encode(texto)));
    const esperado = Array.from(firma, b => b.toString(16).padStart(2, '0')).join('');
    expect(hmacSha256Hex(clave, texto)).toBe(esperado);
  });
});
