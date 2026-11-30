import { HttpClient, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { ArquivoCsv, FaltasDoCliente, FaltasRecorrentes, FiltrosRelatorio, RelatorioComparecimento, VisaoCsv, nomeArquivoCsv, nomeDoAnexo,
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

  faltasDoCliente(unidadeId: number, clienteId: number, filtros: FiltrosRelatorio): Observable<FaltasDoCliente> {
    const { de, ate, servicoId, profissionalId } = parametrosDosFiltros(filtros);
    const params: Record<string, string> = { de, ate };
    if (servicoId) { params['servicoId'] = servicoId; }
    if (profissionalId) { params['profissionalId'] = profissionalId; }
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
