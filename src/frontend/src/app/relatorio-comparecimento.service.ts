import { HttpClient, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { ArquivoCsv, FaltasDoCliente, FaltasRecorrentes, Retorno, FiltrosRelatorio, RelatorioComparecimento, VisaoCsv, nomeArquivoCsv, nomeDoAnexo,
  parametrosDosFiltros } from './relatorio-comparecimento';

/** Chamadas do relatório de comparecimento da filial. */
@Injectable({ providedIn: 'root' })
export class RelatorioComparecimentoApi {
  private readonly http = inject(HttpClient);

  relatorio(unidadeId: number, filtros: FiltrosRelatorio): Observable<RelatorioComparecimento> {
    return this.http.get<RelatorioComparecimento>(this.base(unidadeId), { params: parametrosDosFiltros(filtros) });
  }

  faltasRecorrentes(unidadeId: number, filtros: FiltrosRelatorio): Observable<FaltasRecorrentes> {
    return this.http.get<FaltasRecorrentes>(`${this.base(unidadeId)}/faltas-recorrentes`,
      { params: parametrosDosFiltros(filtros) });
  }

  retorno(unidadeId: number, filtros: FiltrosRelatorio): Observable<Retorno> {
    const { agrupamento, minimoFaltas, ...params } = parametrosDosFiltros(filtros);
    return this.http.get<Retorno>(`${this.base(unidadeId)}/retorno`, { params });
  }

  faltasDoCliente(unidadeId: number, clienteId: number, filtros: FiltrosRelatorio): Observable<FaltasDoCliente> {
    const { agrupamento, minimoFaltas, ...params } = parametrosDosFiltros(filtros);
    return this.http.get<FaltasDoCliente>(`${this.base(unidadeId)}/clientes/${clienteId}/faltas`, { params });
  }

  exportar(unidadeId: number, filtros: FiltrosRelatorio, visao: VisaoCsv): Observable<ArquivoCsv> {
    return this.http.get(`${this.base(unidadeId)}/exportacao`, {
      params: { ...parametrosDosFiltros(filtros), visao }, responseType: 'blob', observe: 'response'
    }).pipe(map((resposta: HttpResponse<Blob>) => ({
      nome: nomeDoAnexo(resposta.headers.get('Content-Disposition'), nomeArquivoCsv(visao, filtros.de, filtros.ate)),
      conteudo: resposta.body ?? new Blob([], { type: 'text/csv' })
    })));
  }

  private base(unidadeId: number): string {
    return `/api/unidades/${unidadeId}/relatorios/comparecimento`;
  }
}
