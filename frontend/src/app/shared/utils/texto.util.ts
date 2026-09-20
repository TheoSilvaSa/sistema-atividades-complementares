/** Remove acentos e normaliza para minúsculas, permitindo comparação/busca textual tolerante
 * a diferenças de acentuação e caixa (ex.: "doacao" encontra "Doação"). */
export function normalizarTexto(texto: string): string {
  return texto
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase();
}
