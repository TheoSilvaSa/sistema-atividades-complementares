export function nomeArquivoDoContentDisposition(contentDisposition: string | null, nomePadrao: string): string {
  if (!contentDisposition) {
    return nomePadrao;
  }
  const codificado = /filename\*=UTF-8''([^;]+)/i.exec(contentDisposition);
  if (codificado) {
    return decodeURIComponent(codificado[1].trim());
  }
  const simples = /filename="?([^";]+)"?/i.exec(contentDisposition);
  return simples ? simples[1].trim() : nomePadrao;
}
