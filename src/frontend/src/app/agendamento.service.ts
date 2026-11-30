import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable, switchMap } from 'rxjs';
import { ResultadoComparecimento } from './comparecimento-acoes';
import { ConsultaHorarios } from './estabelecimento.service';

export type EstadoAgendamento = 'AGENDADO' | 'CONFIRMADO' | 'CANCELADO' | ResultadoComparecimento;

export interface Agendamento {
  id: number;
  unidadeId: number;
  unidadeNome?: string;
  unidadeAtiva?: boolean;
  clienteId: number | null;
  servicoId: number;
  servicoNome: string;
  servicoAtivo?: boolean;
  precoAcordado: number;
  profissionalId: number;
  profissionalNome?: string;
  inicio: string;
  fim: string;
  fusoHorario: string;
  status: EstadoAgendamento;
  criadoEm: string;
  atualizadoEm: string;
  canceladoEm: string | null;
  motivoCancelamento: string | null;
  registradoEm?: string | null;
  observacao?: string | null;
  pendenteRegistro?: boolean;
  corrigivelAte?: string | null;
}

export interface OpcaoCliente {
  id: number;
  nome: string;
}

export interface ResumoPainel {
  proximosAtivos: number;
  realizados: number;
  naoCompareceu: number;
  pendentesRegistro: number;
  cancelados: number;
}

/** Pendentes de registro do dia anterior, calculado no fuso da filial. */
export interface PendentesDoDia {
  data: string;
  fusoHorario: string;
  itens: Agendamento[];
}

/** Contagem de pendentes dos 7 dias anteriores a hoje, só dos dias com algum. */
export interface PendentesAtrasados {
  de: string;
  ate: string;
  fusoHorario: string;
  total: number;
  dias: { data: string; total: number }[];
}

export interface PainelCliente {
  agora: string;
  cliente: { nome: string; telefoneContato: string | null };
  proximo: Agendamento | null;
  proximos: Agendamento[];
  historico: Agendamento[];
  resumo: ResumoPainel;
}

@Injectable({ providedIn: 'root' })
export class AgendamentoApi {
  private readonly http = inject(HttpClient);

  criar(unidadeId: number, dados: { servicoId: number; profissionalId: number;
    inicio: string; clienteId?: number; clienteNome?: string; clienteTelefone?: string },
    chave: string): Observable<Agendamento> {
    return this.mutar(() => this.http.post<Agendamento>(`/api/unidades/${unidadeId}/agendamentos`, dados,
      { headers: { 'Idempotency-Key': chave } }));
  }

  meus(de: string, ate: string, filtros: {
    pagina?: number; status?: EstadoAgendamento; unidadeId?: number; servicoId?: number;
  } = {}): Observable<Agendamento[]> {
    const params: Record<string, string> = {
      de, ate, pagina: String(filtros.pagina ?? 0), tamanho: '100'
    };
    if (filtros.status) { params['status'] = filtros.status; }
    if (filtros.unidadeId != null) { params['unidadeId'] = String(filtros.unidadeId); }
    if (filtros.servicoId != null) { params['servicoId'] = String(filtros.servicoId); }
    return this.http.get<Agendamento[]>('/api/me/agendamentos', { params });
  }

  painel(limiteProximos = 5, limiteHistorico = 5): Observable<PainelCliente> {
    return this.http.get<PainelCliente>('/api/me/painel', {
      params: { limiteProximos: String(limiteProximos), limiteHistorico: String(limiteHistorico) }
    });
  }

  filial(unidadeId: number, de: string, ate: string, profissionalId?: number): Observable<Agendamento[]> {
    const params: Record<string, string> = { de, ate, tamanho: '100' };
    if (profissionalId != null) { params['profissionalId'] = String(profissionalId); }
    return this.http.get<Agendamento[]>(`/api/unidades/${unidadeId}/agendamentos`, { params });
  }

  detalhe(id: number): Observable<Agendamento> {
    return this.http.get<Agendamento>(`/api/agendamentos/${id}`);
  }

  clientesDaUnidade(unidadeId: number): Observable<OpcaoCliente[]> {
    return this.http.get<OpcaoCliente[]>(`/api/unidades/${unidadeId}/clientes`);
  }

  horariosReagendamento(id: number, data: string): Observable<ConsultaHorarios> {
    return this.http.get<ConsultaHorarios>(`/api/agendamentos/${id}/horarios-reagendamento`,
      { params: { data } });
  }

  confirmar(id: number): Observable<Agendamento> {
    return this.mutar(() => this.http.post<Agendamento>(`/api/agendamentos/${id}/confirmacoes`, {}));
  }

  cancelar(id: number, motivo: string): Observable<Agendamento> {
    return this.mutar(() => this.http.post<Agendamento>(`/api/agendamentos/${id}/cancelamentos`, { motivo }));
  }

  reagendar(id: number, inicio: string): Observable<Agendamento> {
    return this.mutar(() => this.http.patch<Agendamento>(`/api/agendamentos/${id}/reagendamento`, { inicio }));
  }

  registrarComparecimento(id: number, resultado: ResultadoComparecimento,
    observacao?: string): Observable<Agendamento> {
    return this.mutar(() => this.http.post<Agendamento>(`/api/agendamentos/${id}/comparecimento`,
      { resultado, observacao }));
  }

  corrigirComparecimento(id: number, resultado: ResultadoComparecimento, motivo: string): Observable<Agendamento> {
    return this.mutar(() => this.http.patch<Agendamento>(`/api/agendamentos/${id}/comparecimento`,
      { resultado, motivo }));
  }

  registrarComparecimentoEmLote(unidadeId: number, resultado: ResultadoComparecimento,
    atendimentoIds: number[], observacao?: string): Observable<Agendamento[]> {
    return this.mutar(() => this.http.post<Agendamento[]>(`/api/unidades/${unidadeId}/comparecimentos`,
      { resultado, atendimentoIds, observacao }));
  }

  pendentesDoDiaAnteriorDaFilial(unidadeId: number, profissionalId?: number | null): Observable<PendentesDoDia> {
    const params: Record<string, string> = {};
    if (profissionalId != null) { params['profissionalId'] = String(profissionalId); }
    return this.http.get<PendentesDoDia>(`/api/unidades/${unidadeId}/comparecimentos/pendentes/dia-anterior`,
      { params });
  }

  /** Registros e correções do comparecimento com o autor, do mais antigo ao mais novo (só equipe). */
  historicoComparecimento(id: number): Observable<{ id: number; autorNome: string }[]> {
    return this.http.get<{ id: number; autorNome: string }[]>(`/api/agendamentos/${id}/comparecimento/historico`);
  }

  pendentesDoDiaAnteriorDoProfissional(): Observable<PendentesDoDia> {
    return this.http.get<PendentesDoDia>('/api/painel/comparecimentos/pendentes/dia-anterior');
  }

  pendentesAtrasadosDaFilial(unidadeId: number, profissionalId?: number | null): Observable<PendentesAtrasados> {
    const params: Record<string, string> = {};
    if (profissionalId != null) { params['profissionalId'] = String(profissionalId); }
    return this.http.get<PendentesAtrasados>(`/api/unidades/${unidadeId}/comparecimentos/pendentes/atrasados`,
      { params });
  }

  pendentesAtrasadosDoProfissional(): Observable<PendentesAtrasados> {
    return this.http.get<PendentesAtrasados>('/api/painel/comparecimentos/pendentes/atrasados');
  }

  /** Pendentes de um período (usado para um dia atrasado escolhido na lista). */
  pendentesDaFilial(unidadeId: number, de: string, ate: string,
    profissionalId?: number | null): Observable<Agendamento[]> {
    const params: Record<string, string> = { de, ate };
    if (profissionalId != null) { params['profissionalId'] = String(profissionalId); }
    return this.http.get<Agendamento[]>(`/api/unidades/${unidadeId}/comparecimentos/pendentes`, { params });
  }

  pendentesDoProfissional(de: string, ate: string): Observable<Agendamento[]> {
    return this.http.get<Agendamento[]>('/api/painel/comparecimentos/pendentes', { params: { de, ate } });
  }

  private mutar<T>(acao: () => Observable<T>): Observable<T> {
    return this.http.get('/api/autenticacao/csrf').pipe(switchMap(() => acao()));
  }
}
