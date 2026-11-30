import { nomeStatus } from './comparecimento-acoes';

/**
 * Linha do tempo do atendimento (`/agendamentos/:id/historico`), descrita em
 * SPEC/2026-11-29-marcacao-de-comparecimento-na-agenda.md.
 */

/** Evento de `GET /api/agendamentos/{id}/eventos`. */
export interface EventoAgendamento {
  id: number;
  tipo: string;
  ocorridoEm: string;
  estadoAnterior: string | null;
  estadoNovo: string;
  inicioAnterior: string | null;
  inicioNovo: string;
  motivo: string | null;
}

/** Linha de `GET /api/agendamentos/{id}/comparecimento/historico`, só para a equipe. */
export interface RegistroComAutor {
  id: number;
  autorNome: string;
}

export type EventoComAutor = EventoAgendamento & { autorNome: string | null };

const NOMES_EVENTO: Record<string, string> = {
  CRIACAO: 'Criação',
  CONFIRMACAO: 'Confirmação',
  CANCELAMENTO: 'Cancelamento',
  REAGENDAMENTO: 'Reagendamento',
  COMPARECIMENTO: 'Comparecimento',
  FALTA: 'Falta',
  CORRECAO_REGISTRO: 'Correção do registro'
};

export function nomeEvento(tipo: string): string {
  return NOMES_EVENTO[tipo] ?? tipo;
}

/** "Agendado → Realizado"; a criação parte de "Novo". */
export function transicao(evento: EventoAgendamento): string {
  const antes = evento.estadoAnterior ? nomeStatus(evento.estadoAnterior) : 'Novo';
  return `${antes} → ${nomeStatus(evento.estadoNovo)}`;
}

/** O horário só interessa nos eventos que o definem ou mudam. */
export function mostraHorario(evento: EventoAgendamento): boolean {
  return evento.tipo === 'CRIACAO' || evento.tipo === 'REAGENDAMENTO'
    || (evento.inicioAnterior !== null && evento.inicioAnterior !== evento.inicioNovo);
}

/**
 * Junta o autor dos registros de comparecimento aos eventos da linha do tempo.
 * Os dois endpoints usam o mesmo id de evento de auditoria.
 */
export function comAutores(eventos: readonly EventoAgendamento[],
  registros: readonly RegistroComAutor[]): EventoComAutor[] {
  const autores = new Map(registros.map(registro => [registro.id, registro.autorNome]));
  return eventos.map(evento => ({ ...evento, autorNome: autores.get(evento.id) ?? null }));
}

/** Rótulo do motivo: na correção é a justificativa; no cancelamento, o motivo informado. */
export function rotuloMotivo(tipo: string): string {
  return tipo === 'CORRECAO_REGISTRO' ? 'Justificativa' : 'Motivo';
}

export interface DestinoVoltar {
  rota: string;
  rotulo: string;
}

/** Cada perfil volta para a própria agenda. */
export function destinoVoltar(perfil: string | null | undefined): DestinoVoltar {
  switch (perfil) {
    case 'PROFISSIONAL': return { rota: '/profissional/agenda', rotulo: 'Voltar à minha agenda' };
    case 'RECEPCAO':
    case 'ADMINISTRADOR': return { rota: '/equipe/agendamentos', rotulo: 'Voltar à agenda da filial' };
    default: return { rota: '/meus-agendamentos', rotulo: 'Voltar aos agendamentos' };
  }
}

/** A equipe vê autores e ações; o cliente só a linha do tempo. */
export function ehEquipe(perfil: string | null | undefined): boolean {
  return perfil === 'PROFISSIONAL' || perfil === 'RECEPCAO' || perfil === 'ADMINISTRADOR';
}
