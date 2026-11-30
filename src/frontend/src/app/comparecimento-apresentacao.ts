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

/** Resumo do painel do cliente devolvido por `GET /api/me/painel`. */
export interface ResumoCliente extends IndicadoresComparecimento {
  proximosAtivos: number;
  cancelados: number;
}

export interface CartaoResumo {
  chave: 'proximos' | 'realizados' | 'faltas' | 'pendentes' | 'cancelados';
  titulo: string;
  valor: number;
  /** Explica o número quando ele pode surpreender o cliente. */
  dica?: string;
}

/**
 * Cartões do resumo do cliente. "Realizados" conta só o que a equipe registrou
 * como comparecimento; atendimentos passados sem registro aparecem à parte.
 * O cartão de pendentes só aparece quando há algum, para não poluir o painel.
 */
export function cartoesResumoCliente(resumo: ResumoCliente): CartaoResumo[] {
  const cartoes: CartaoResumo[] = [
    { chave: 'proximos', titulo: 'Próximos atendimentos', valor: resumo.proximosAtivos },
    { chave: 'realizados', titulo: 'Realizados', valor: resumo.realizados },
    { chave: 'faltas', titulo: 'Faltas', valor: resumo.naoCompareceu }
  ];
  if (resumo.pendentesRegistro > 0) {
    cartoes.push({ chave: 'pendentes', titulo: 'Aguardando registro', valor: resumo.pendentesRegistro,
      dica: 'A equipe ainda vai registrar se você compareceu.' });
  }
  cartoes.push({ chave: 'cancelados', titulo: 'Cancelados', valor: resumo.cancelados });
  return cartoes;
}

/** Frase da trajetória do cliente; vazia enquanto não houver resultado registrado. */
export function trajetoriaCliente(resumo: IndicadoresComparecimento): string {
  const registrados = resumo.realizados + resumo.naoCompareceu;
  if (registrados === 0) { return ''; }
  const atendimentos = registrados === 1 ? 'atendimento registrado' : 'atendimentos registrados';
  return `Você compareceu a ${resumo.realizados} de ${registrados} ${atendimentos} `
    + `(${rotuloTaxaComparecimento(resumo)}).`;
}

/** Parâmetros da agenda da filial (`/equipe/agendamentos`) para registrar os pendentes de um dia. */
export interface DestinoPendentes {
  data: string;
  profissionalId?: number;
}

/**
 * Atalho do relatório para a agenda do dia: só quando o dia tem pendentes de
 * registro, levando o filtro de profissional que o relatório estiver usando.
 */
export function destinoRegistroPendentes(data: string, indicadores: IndicadoresComparecimento,
  profissionalId?: number | null): DestinoPendentes | null {
  if (indicadores.pendentesRegistro <= 0) { return null; }
  return profissionalId != null ? { data, profissionalId } : { data };
}
