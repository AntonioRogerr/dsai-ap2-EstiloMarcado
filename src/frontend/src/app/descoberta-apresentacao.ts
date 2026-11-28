/** Quantas correspondências da busca o cartão da filial mostra pelo nome. */
export const CORRESPONDENCIAS_VISIVEIS = 3;

/**
 * Linha "Encontrado em" do cartão da filial: os itens do catálogo que casaram
 * com a busca, até três pelo nome e "e mais N" para o restante. Sem
 * correspondências (sem busca, ou busca pelo nome da filial), devolve `null`.
 */
export function textoCorrespondencias(correspondencias: readonly string[] | null | undefined): string | null {
  const itens = (correspondencias ?? []).map((item) => item.trim()).filter((item) => item.length > 0);
  if (itens.length === 0) {
    return null;
  }
  const visiveis = itens.slice(0, CORRESPONDENCIAS_VISIVEIS);
  const restantes = itens.length - visiveis.length;
  const lista = restantes > 0 ? `${visiveis.join(', ')} e mais ${restantes}` : juntarComE(visiveis);
  return `Encontrado em: ${lista}`;
}

/** "A", "A e B", "A, B e C". */
function juntarComE(itens: string[]): string {
  if (itens.length === 1) {
    return itens[0];
  }
  return `${itens.slice(0, -1).join(', ')} e ${itens[itens.length - 1]}`;
}
