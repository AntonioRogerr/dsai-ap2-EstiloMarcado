/** Contagens de comparecimento que o relatorio operacional devolve por dia e no total. */
export interface IndicadoresComparecimento {
  realizados: number;
  naoCompareceu: number;
  pendentesRegistro: number;
}

/**
 * Percentual de comparecimento entre os atendimentos com resultado registrado,
 * arredondado para inteiro. Sem nenhum resultado registrado nao ha taxa.
 */
export function taxaComparecimento(indicadores: IndicadoresComparecimento): number | null {
  const registrados = indicadores.realizados + indicadores.naoCompareceu;
  if (registrados <= 0) return null;
  return Math.round((indicadores.realizados / registrados) * 100);
}

/** Texto da taxa para a tela: "75%" ou "sem registros". */
export function rotuloTaxaComparecimento(indicadores: IndicadoresComparecimento): string {
  const taxa = taxaComparecimento(indicadores);
  return taxa === null ? 'sem registros' : `${taxa}%`;
}

/** Linha curta de comparecimento de um dia, omitindo o que estiver zerado. */
export function resumoComparecimento(indicadores: IndicadoresComparecimento): string {
  const partes: string[] = [];
  if (indicadores.realizados > 0) partes.push(`Realizados ${indicadores.realizados}`);
  if (indicadores.naoCompareceu > 0) partes.push(`Faltas ${indicadores.naoCompareceu}`);
  if (indicadores.pendentesRegistro > 0) partes.push(`Pendentes de registro ${indicadores.pendentesRegistro}`);
  return partes.length === 0 ? 'Sem atendimentos passados' : partes.join(' · ');
}
