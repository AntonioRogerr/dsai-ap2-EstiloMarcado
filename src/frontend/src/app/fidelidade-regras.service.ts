import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map, switchMap } from 'rxjs';
import { ComparacaoDeVersoes, ImpactoDaProposta, PedidoDeSimulacao, ResultadoDaSimulacao } from './fidelidade-apresentacao';
import { OpcaoDoCatalogo, PropostaDeRegra, VersaoDeRegra } from './fidelidade-regras';

export interface VariacaoParaBonus { id: number; nome: string; }

/** Chamadas das regras de fidelidade de um estabelecimento. */
@Injectable({ providedIn: 'root' })
export class FidelidadeRegrasApi {
  private readonly http = inject(HttpClient);

  historico(estabelecimentoId: number): Observable<VersaoDeRegra[]> {
    return this.http.get<VersaoDeRegra[]>(`${this.base(estabelecimentoId)}/regras`);
  }

  publicar(estabelecimentoId: number, proposta: PropostaDeRegra): Observable<VersaoDeRegra> {
    return this.comCsrf(() => this.http.post<VersaoDeRegra>(`${this.base(estabelecimentoId)}/regras`, proposta));
  }

  comparar(estabelecimentoId: number, de: number, para: number): Observable<ComparacaoDeVersoes> {
    return this.http.get<ComparacaoDeVersoes>(`${this.base(estabelecimentoId)}/regras/${de}/comparacao/${para}`);
  }

  cancelar(estabelecimentoId: number, numero: number): Observable<VersaoDeRegra> {
    return this.comCsrf(() => this.http.delete<VersaoDeRegra>(`${this.base(estabelecimentoId)}/regras/${numero}`));
  }

  simular(estabelecimentoId: number, pedido: PedidoDeSimulacao): Observable<ResultadoDaSimulacao> {
    return this.comCsrf(() => this.http.post<ResultadoDaSimulacao>(`${this.base(estabelecimentoId)}/simulacao`,
      pedido));
  }

  impacto(estabelecimentoId: number, de: string, ate: string, proposta: PropostaDeRegra): Observable<ImpactoDaProposta> {
    return this.comCsrf(() => this.http.post<ImpactoDaProposta>(`${this.base(estabelecimentoId)}/impacto`,
      { de, ate, proposta }));
  }

  /** Categorias públicas da filial, para escolher o alvo de um bônus. */
  categorias(unidadeId: number): Observable<OpcaoDoCatalogo[]> {
    return this.http.get<{ categorias: OpcaoDoCatalogo[] }>(`/api/unidades/${unidadeId}/catalogo`)
      .pipe(map(catalogo => catalogo.categorias.map(({ id, nome }) => ({ id, nome }))));
  }

  /** Variações ativas do serviço, para escolher o alvo de um bônus. */
  variacoes(servicoId: number): Observable<VariacaoParaBonus[]> {
    return this.http.get<VariacaoParaBonus[]>(`/api/servicos/${servicoId}/variacoes`);
  }

  private base(estabelecimentoId: number): string {
    return `/api/estabelecimentos/${estabelecimentoId}/fidelidade`;
  }

  /** Garante o cookie de CSRF antes de uma escrita, como o restante do app. */
  private comCsrf<T>(acao: () => Observable<T>): Observable<T> {
    return this.http.get('/api/autenticacao/csrf').pipe(switchMap(() => acao()));
  }
}
