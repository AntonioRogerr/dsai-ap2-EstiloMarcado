import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { AuthService } from './auth.service';
import { EstadoListaComponent } from './estado-lista.component';
import { GraficoBarrasComponent } from './grafico-barras.component';
import { EstabelecimentoService, Profissional, ServicoPublico } from './estabelecimento.service';
import { formatarFuso } from './fuso-apresentacao';
import { FaltasDoCliente, FaltasRecorrentes, FiltrosRelatorio, LinhaRelatorio, Ordenacao, Retorno, RelatorioComparecimento, VisaoCsv, atalhosDePeriodo,
  avisoCobertura, cartoesDoRetorno, cartoesDoTotal, resumoRetorno, filtrosDaUrl, formatarTaxa, ordenarLinhas,
  parametrosDosFiltros, pontosDoPeriodo, pontosDosDias,
  momentoCritico, relatorioVazio, rotuloPeriodoAnterior, variacaoDaLinha, rotuloFaixa, rotuloUltimaFalta, salvarArquivo, textoMomentoCritico, validarPeriodo, MINIMO_FALTAS_MAXIMO, MINIMO_FALTAS_PADRAO }
  from './relatorio-comparecimento';
import { RelatorioComparecimentoApi } from './relatorio-comparecimento.service';

@Component({
  selector: 'app-relatorio-comparecimento', standalone: true,
  imports: [FormsModule, RouterLink, EstadoListaComponent, GraficoBarrasComponent], changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .tabela-relatorio { overflow-x: auto; }
    .tabela-relatorio table { width: 100%; border-collapse: collapse; font-size: .95rem; }
    .tabela-relatorio th, .tabela-relatorio td { padding: .55rem .6rem; text-align: right; white-space: nowrap;
      border-bottom: 1px solid var(--soft); }
    .tabela-relatorio th:first-child, .tabela-relatorio td:first-child { text-align: left; white-space: normal; }
    .melhorou { color: #295f42; } .piorou { color: #8f2435; } .estavel { color: inherit; }
    .variacao { display: block; font-size: .85rem; }
    .sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
    .cabecalho-visao { display: flex; align-items: center; justify-content: space-between; gap: .75rem;
      flex-wrap: wrap; }
  `],
  template: `<div class="page-stack">
    <header class="page-heading"><p class="eyebrow">Gestão</p><h1>Relatório de comparecimento</h1>
      <p>Taxas de comparecimento e de faltas da filial, com base no que a equipe registrou.</p></header>
    <section class="surface-panel" aria-labelledby="filtros-titulo">
      <h2 id="filtros-titulo">Filtros</h2>
      <div class="form-actions" role="group" aria-label="Atalhos de período">
        @for (a of atalhos; track a.chave) {
          <button class="button ghost" type="button" (click)="usarAtalho(a.de, a.ate)">{{ a.rotulo }}</button>
        }
      </div>
      <form (ngSubmit)="aplicar()"><div class="form-grid">
        <label>De <input type="date" name="de" required [(ngModel)]="filtros.de"></label>
        <label>Até <input type="date" name="ate" required [(ngModel)]="filtros.ate"></label>
        <label>Agrupar por <select name="agrupamento" [(ngModel)]="filtros.agrupamento">
          <option value="DIA">Dia</option><option value="SEMANA">Semana</option><option value="MES">Mês</option>
        </select></label>
        <label>Serviço <select name="servico" [(ngModel)]="filtros.servicoId">
          <option [ngValue]="null">Todos</option>
          @for (s of servicos(); track s.id) { <option [ngValue]="s.id">{{ s.nome }}</option> }
        </select></label>
        <label>Profissional <select name="profissional" [(ngModel)]="filtros.profissionalId">
          <option [ngValue]="null">Todos</option>
          @for (p of profissionais(); track p.id) { <option [ngValue]="p.id">{{ p.nome }}</option> }
        </select></label>
        <label>Categoria <select name="categoria" [(ngModel)]="filtros.categoriaId">
          <option [ngValue]="null">Todas</option>
          @for (c of categorias(); track c.id) { <option [ngValue]="c.id">{{ c.nome }}</option> }
        </select></label>
        <label>Faltas recorrentes a partir de
          <input type="number" name="minimoFaltas" [min]="minimoPadrao" [max]="minimoMaximo"
            [(ngModel)]="filtros.minimoFaltas"></label>
      </div>
      @if (erroPeriodo()) { <p class="notice error" role="alert">{{ erroPeriodo() }}</p> }
      <div class="form-actions"><button class="button primary" type="submit">Atualizar relatório</button></div>
      </form>
    </section>

    @if (estado() !== 'conteudo') {
      <app-estado-lista [estado]="estado()" icone="sparkles"
        [titulo]="estado() === 'carregando' ? 'Carregando o relatório…' : estado() === 'erro'
          ? 'Não foi possível carregar o relatório' : 'Nenhum atendimento no período'"
        [descricao]="estado() === 'erro' ? erro() : estado() === 'sem-dados'
          ? 'Escolha outro período ou remova os filtros.' : ''">
        @if (estado() === 'erro') { <button class="button primary" type="button" (click)="carregar()">Tentar novamente</button> }
      </app-estado-lista>
    }

    @if (estado() === 'conteudo' && relatorio(); as r) {
      <section class="surface-panel" aria-labelledby="total-titulo">
        <h2 id="total-titulo">Total do período</h2>
        <p class="muted-copy">Fuso da filial: {{ formatarFuso(r.fusoHorario, r.geradoEm) }}. As taxas consideram
          só atendimentos com resultado registrado.</p>
        <div class="overview-grid">
          @for (c of cartoes(); track c.chave) { <p>{{ c.titulo }}: <strong>{{ c.valor }}</strong>
            @if (c.variacao; as v) { <span class="variacao" [class]="v.tendencia">{{ v.texto }} ({{ v.descricao }})</span> }</p> }
        </div>
        <p class="muted-copy">{{ periodoAnterior(r) }}.</p>
        @if (aviso(); as texto) { <p class="notice" role="status">{{ texto }}</p> }
      </section>

      @for (v of visoesPorItem; track v.visao) {
        <section class="surface-panel" [attr.aria-labelledby]="'titulo-' + v.visao">
          <div class="cabecalho-visao"><h2 [id]="'titulo-' + v.visao">{{ v.titulo }}</h2>
            <div class="form-actions">
              @if (v.ordenavel) { <label>Ordenar por <select [name]="'ordem-' + v.visao" [ngModel]="ordem()"
                (ngModelChange)="ordem.set($event)">
                <option value="nome">Nome</option><option value="faltas">Taxa de faltas</option></select></label> }
              <button class="button ghost" type="button" [disabled]="baixando() === v.visao"
                (click)="baixar(v.visao)">Baixar CSV</button>
            </div></div>
          @if (v.visao === 'DIA_DA_SEMANA') {
            @if (destaque(); as texto) { <p class="notice" role="status">{{ texto }}</p> }
            <app-grafico-barras titulo="Taxa de faltas por dia da semana" [pontos]="pontosDias()" />
          }
          <div class="tabela-relatorio"><table>
            <thead><tr><th scope="col">{{ v.coluna }}</th><th scope="col">Realizados</th><th scope="col">Faltas</th>
              <th scope="col">Pendentes</th><th scope="col">Comparecimento</th><th scope="col">Faltas (%)</th>
              @if (v.ordenavel) { <th scope="col">Faltas vs. anterior</th> }</tr></thead>
            <tbody>
              @for (l of linhas(v.visao); track l.id) {
                <tr><td>{{ l.nome }}</td><td>{{ l.indicadores.realizados }}</td><td>{{ l.indicadores.faltas }}</td>
                  <td>{{ l.indicadores.pendentes }}</td><td>{{ taxa(l.indicadores.taxaComparecimento) }}</td>
                  <td>{{ taxa(l.indicadores.taxaFaltas) }}</td>
                  @if (v.ordenavel) { <td>@if (variacao(v.visao, l); as d) {
                    <span [class]="d.tendencia">{{ d.texto }}</span> } @else { — }</td> }</tr>
              }
            </tbody>
          </table></div>
        </section>
      }

      <section class="surface-panel" aria-labelledby="titulo-periodo">
        <div class="cabecalho-visao"><h2 id="titulo-periodo">Ao longo do período</h2>
          <button class="button ghost" type="button" [disabled]="baixando() === 'PERIODO'"
            (click)="baixar('PERIODO')">Baixar CSV</button></div>
        <app-grafico-barras titulo="Taxa de comparecimento ao longo do período" [pontos]="pontosPeriodo()" />
        <div class="tabela-relatorio"><table>
          <thead><tr><th scope="col">Período</th><th scope="col">Realizados</th><th scope="col">Faltas</th>
            <th scope="col">Pendentes</th><th scope="col">Comparecimento</th></tr></thead>
          <tbody>
            @for (f of r.porPeriodo; track f.inicio) {
              <tr><td>{{ faixa(f, r.agrupamento) }}</td><td>{{ f.indicadores.realizados }}</td>
                <td>{{ f.indicadores.faltas }}</td><td>{{ f.indicadores.pendentes }}</td>
                <td>{{ taxa(f.indicadores.taxaComparecimento) }}</td></tr>
            }
          </tbody>
        </table></div>
      </section>
    }

    @if (estado() === 'conteudo' && retorno(); as rt) {
      <section class="surface-panel" aria-labelledby="titulo-retorno">
        <div class="cabecalho-visao"><h2 id="titulo-retorno">Retorno depois da falta</h2>
          <button class="button ghost" type="button" [disabled]="baixando() === 'RETORNO'"
            (click)="baixar('RETORNO')">Baixar CSV</button></div>
        <p class="muted-copy">{{ resumoRetorno(rt.total) }} Conta a última falta de cada cliente no período e
          qualquer atendimento realizado depois dela na filial.</p>
        @if (rt.total.clientes > 0) {
          <div class="overview-grid">
            @for (c of cartoesRetorno(rt.total); track c.chave) { <p>{{ c.titulo }}: <strong>{{ c.valor }}</strong></p> }
          </div>
          <div class="tabela-relatorio"><table>
            <thead><tr><th scope="col">Profissional da última falta</th><th scope="col">Clientes</th>
              <th scope="col">Voltaram</th><th scope="col">Reagendaram</th><th scope="col">Sem retorno</th>
              <th scope="col">Retorno</th></tr></thead>
            <tbody>
              @for (l of rt.porProfissional; track l.id) {
                <tr><td>{{ l.nome }}</td><td>{{ l.retorno.clientes }}</td><td>{{ l.retorno.voltaram }}</td>
                  <td>{{ l.retorno.reagendaram }}</td><td>{{ l.retorno.semRetorno }}</td>
                  <td>{{ taxa(l.retorno.taxaRetorno) }}</td></tr>
              }
            </tbody>
          </table></div>
        }
      </section>
    }

    @if (estado() === 'conteudo' && faltas(); as f) {
      <section class="surface-panel" aria-labelledby="titulo-faltas">
        <div class="cabecalho-visao"><h2 id="titulo-faltas">Clientes com faltas recorrentes</h2>
          <button class="button ghost" type="button" [disabled]="baixando() === 'FALTAS_RECORRENTES'"
            (click)="baixar('FALTAS_RECORRENTES')">Baixar CSV</button></div>
        <p class="muted-copy">Clientes com {{ f.minimoFaltas }} ou mais faltas no período.</p>
        @if (f.clientes.length === 0) {
          <p class="muted-copy" role="status">Nenhum cliente com faltas recorrentes no período.</p>
        } @else {
          <div class="tabela-relatorio"><table>
            <thead><tr><th scope="col">Cliente</th><th scope="col">Telefone</th><th scope="col">Faltas</th>
              <th scope="col">Realizados</th><th scope="col">Faltas (%)</th><th scope="col">Última falta</th>
              <th scope="col"><span class="sr-only">Ações</span></th></tr></thead>
            <tbody>
              @for (c of f.clientes; track c.clienteId) {
                <tr><td>{{ c.nome }}</td><td>{{ c.telefone || '—' }}</td><td>{{ c.faltas }}</td>
                  <td>{{ c.realizados }}</td><td>{{ taxa(c.taxaFaltas) }}</td>
                  <td>{{ ultimaFalta(c.ultimaFalta) }}</td>
                  <td><button class="text-link" type="button" [attr.aria-expanded]="clienteAberto() === c.clienteId"
                    (click)="verFaltas(c.clienteId)">{{ clienteAberto() === c.clienteId ? 'Ocultar' : 'Ver faltas' }}</button></td></tr>
              }
            </tbody>
          </table></div>
          @if (faltasDoCliente(); as fc) {
            <div class="surface-panel" role="region" [attr.aria-label]="'Faltas de ' + fc.nome">
              <h3>Faltas de {{ fc.nome }}</h3>
              <ul class="user-list">
                @for (falta of fc.faltas; track falta.atendimentoId) {
                  <li><strong>{{ ultimaFalta(falta.inicio) }}</strong> · {{ falta.servico }} com {{ falta.profissional }}
                    @if (falta.observacao) { <span class="muted-copy"> · {{ falta.observacao }}</span> }
                    <a class="text-link" [routerLink]="['/agendamentos', falta.atendimentoId, 'historico']">Histórico</a></li>
                }
              </ul>
            </div>
          }
          @if (erroCliente()) { <p class="notice error" role="alert">{{ erroCliente() }}</p> }
          @if (f.limitado) { <p class="muted-copy">Mostrando os {{ f.clientes.length }} clientes com mais faltas.
            Baixe o CSV ou aumente o mínimo de faltas.</p> }
        }
      </section>
    }
    @if (erroDownload()) { <p class="notice error" role="alert">{{ erroDownload() }}</p> }
  </div>`
})
export class RelatorioComparecimentoComponent {
  readonly formatarFuso = formatarFuso;
  readonly taxa = formatarTaxa;
  readonly faixa = rotuloFaixa;
  readonly ultimaFalta = rotuloUltimaFalta;
  readonly minimoPadrao = MINIMO_FALTAS_PADRAO;
  readonly minimoMaximo = MINIMO_FALTAS_MAXIMO;
  readonly atalhos = atalhosDePeriodo(new Date());
  readonly visoesPorItem: { visao: VisaoPorItem; titulo: string; coluna: string; ordenavel: boolean }[] = [
    { visao: 'PROFISSIONAL', titulo: 'Por profissional', coluna: 'Profissional', ordenavel: true },
    { visao: 'SERVICO', titulo: 'Por serviço', coluna: 'Serviço', ordenavel: true },
    { visao: 'CATEGORIA', titulo: 'Por categoria', coluna: 'Categoria', ordenavel: true },
    { visao: 'DIA_DA_SEMANA', titulo: 'Quando os clientes faltam: dia da semana', coluna: 'Dia', ordenavel: false },
    { visao: 'HORARIO', titulo: 'Quando os clientes faltam: horário', coluna: 'Horário', ordenavel: false }
  ];

  private readonly api = inject(RelatorioComparecimentoApi);
  private readonly auth = inject(AuthService);
  private readonly catalogo = inject(EstabelecimentoService);
  private readonly rota = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  filtros: FiltrosRelatorio = filtrosDaUrl({}, new Date());
  readonly relatorio = signal<RelatorioComparecimento | null>(null);
  readonly faltas = signal<FaltasRecorrentes | null>(null);
  readonly retorno = signal<Retorno | null>(null);
  readonly cartoesRetorno = cartoesDoRetorno;
  readonly resumoRetorno = resumoRetorno;
  readonly carregando = signal(false);
  readonly erro = signal('');
  readonly erroPeriodo = signal('');
  readonly erroDownload = signal('');
  readonly baixando = signal<VisaoCsv | null>(null);
  readonly ordem = signal<Ordenacao>('nome');
  readonly clienteAberto = signal<number | null>(null);
  readonly faltasDoCliente = signal<FaltasDoCliente | null>(null);
  readonly erroCliente = signal('');
  /** Categorias da filial vêm na resposta do relatório: a listagem do catálogo é só do administrador. */
  readonly categorias = computed(() => this.relatorio()?.categorias ?? []);
  readonly servicos = signal<ServicoPublico[]>([]);
  readonly profissionais = signal<Profissional[]>([]);

  readonly estado = computed(() => {
    if (this.carregando()) { return 'carregando' as const; }
    if (this.erro()) { return 'erro' as const; }
    const r = this.relatorio();
    if (!r) { return 'carregando' as const; }
    return relatorioVazio(r) ? 'sem-dados' as const : 'conteudo' as const;
  });
  readonly cartoes = computed(() => cartoesDoTotal(this.relatorio()?.total ?? zerado(),
    this.relatorio()?.periodoAnterior?.total));
  readonly periodoAnterior = (r: RelatorioComparecimento) => rotuloPeriodoAnterior(r.periodoAnterior);
  readonly pontosPeriodo = computed(() => { const r = this.relatorio(); return r ? pontosDoPeriodo(r) : []; });
  readonly pontosDias = computed(() => { const r = this.relatorio(); return r ? pontosDosDias(r) : []; });
  readonly aviso = computed(() => avisoCobertura(this.relatorio()?.total ?? zerado()));
  readonly destaque = computed(() => {
    const r = this.relatorio();
    return r ? textoMomentoCritico(momentoCritico(r.porDiaDaSemana), momentoCritico(r.porHorario)) : null;
  });

  constructor() {
    const unidadeId = this.unidadeId();
    if (unidadeId) {
      this.catalogo.servicosDisponiveis(unidadeId).subscribe({ next: dados => this.servicos.set(dados) });
      this.catalogo.profissionais(unidadeId).subscribe({ next: dados => this.profissionais.set(dados) });
    }
    this.rota.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(mapa => {
      const parametros: Record<string, string | null> = {};
      for (const chave of mapa.keys) { parametros[chave] = mapa.get(chave); }
      this.filtros = filtrosDaUrl(parametros, new Date());
      this.carregar();
    });
  }

  linhas(visao: VisaoPorItem) {
    const r = this.relatorio();
    if (!r) { return []; }
    switch (visao) {
      case 'PROFISSIONAL': return ordenarLinhas(r.porProfissional, this.ordem());
      case 'SERVICO': return ordenarLinhas(r.porServico, this.ordem());
      case 'CATEGORIA': return ordenarLinhas(r.porCategoria, this.ordem());
      case 'DIA_DA_SEMANA': return r.porDiaDaSemana;
      case 'HORARIO': return r.porHorario;
    }
  }

  variacao(visao: VisaoPorItem, linha: LinhaRelatorio) {
    const anterior = this.relatorio()?.periodoAnterior;
    const anteriores = { PROFISSIONAL: anterior?.porProfissional, SERVICO: anterior?.porServico,
      CATEGORIA: anterior?.porCategoria };
    return visao in anteriores ? variacaoDaLinha(linha, anteriores[visao as keyof typeof anteriores]) : null;
  }

  /** Abre ou fecha as faltas do cliente; só uma lista aberta por vez. */
  verFaltas(clienteId: number): void {
    const unidadeId = this.unidadeId();
    this.erroCliente.set('');
    if (this.clienteAberto() === clienteId || !unidadeId) {
      this.clienteAberto.set(null);
      this.faltasDoCliente.set(null);
      return;
    }
    this.clienteAberto.set(clienteId);
    this.faltasDoCliente.set(null);
    this.api.faltasDoCliente(unidadeId, clienteId, this.filtros).subscribe({
      next: dados => { if (this.clienteAberto() === clienteId) { this.faltasDoCliente.set(dados); } },
      error: () => this.erroCliente.set('Não foi possível carregar as faltas deste cliente.')
    });
  }

  usarAtalho(de: string, ate: string): void {
    this.filtros = { ...this.filtros, de, ate };
    this.aplicar();
  }

  /** Leva os filtros para a URL; a mudança da URL recarrega o relatório. */
  aplicar(): void {
    const problema = validarPeriodo(this.filtros.de, this.filtros.ate);
    this.erroPeriodo.set(problema ?? '');
    if (problema) { return; }
    void this.router.navigate([], { relativeTo: this.rota, queryParams: parametrosDosFiltros(this.filtros) });
  }

  carregar(): void {
    const unidadeId = this.unidadeId();
    if (!unidadeId) { this.erro.set('Filial não disponível para a sua conta.'); return; }
    this.carregando.set(true);
    this.erro.set('');
    forkJoin({ relatorio: this.api.relatorio(unidadeId, this.filtros),
      faltas: this.api.faltasRecorrentes(unidadeId, this.filtros),
      retorno: this.api.retorno(unidadeId, this.filtros) }).subscribe({
      next: ({ relatorio, faltas, retorno }) => {
        this.retorno.set(retorno);
        this.relatorio.set(relatorio);
        this.clienteAberto.set(null);
        this.faltasDoCliente.set(null);
        this.faltas.set(faltas);
        this.carregando.set(false);
      },
      error: () => {
        this.carregando.set(false);
        this.erro.set('Verifique o período e os filtros e tente novamente.');
      }
    });
  }

  baixar(visao: VisaoCsv): void {
    const unidadeId = this.unidadeId();
    if (!unidadeId || this.baixando()) { return; }
    this.baixando.set(visao);
    this.erroDownload.set('');
    this.api.exportar(unidadeId, this.filtros, visao).subscribe({
      next: arquivo => { salvarArquivo(arquivo); this.baixando.set(null); },
      error: () => { this.baixando.set(null); this.erroDownload.set('Não foi possível baixar o CSV. Tente novamente.'); }
    });
  }

  private unidadeId(): number | null {
    return this.auth.sessao()?.unidadeId ?? null;
  }
}

type VisaoPorItem = 'PROFISSIONAL' | 'SERVICO' | 'CATEGORIA' | 'DIA_DA_SEMANA' | 'HORARIO';

function zerado() {
  return { realizados: 0, faltas: 0, pendentes: 0, futuros: 0, cancelados: 0, taxaComparecimento: null,
    taxaFaltas: null, coberturaRegistro: null };
}
