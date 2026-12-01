import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { mensagemDaApi, periodoPadraoDoImpacto, pontos } from './fidelidade-apresentacao';
import { PainelDePontos, barrasDosCreditos, cartoesDoPainel, diaCurto, diasComMovimento,
  linhasDaSituacao } from './fidelidade-painel';
import { urlDosLancamentosCsv } from './fidelidade-carteiras';
import { FidelidadeRegrasApi } from './fidelidade-regras.service';
import { erroDoPeriodoDoImpacto } from './fidelidade-validacao';

/** Painel de pontos do estabelecimento: movimento de um período e situação de agora. */
@Component({
  selector: 'app-fidelidade-painel', standalone: true, imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .cartoes { display: grid; grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr)); gap: .75rem; }
    .cartoes article { border: 1px solid var(--line); border-radius: 12px; padding: .75rem; }
    .cartoes strong { display: block; font-size: 1.25rem; }
    .barras { list-style: none; padding: 0; display: grid; gap: .25rem; }
    .barras li { display: grid; grid-template-columns: 3.5rem 1fr 6.5rem; gap: .5rem; align-items: center; }
    .barra { height: .8rem; border-radius: 4px; background: #a3445f; min-width: 1px; }
    .barras .valor { text-align: right; font-size: .9rem; }
    .tabela-painel { overflow-x: auto; }
    .tabela-painel table { width: 100%; border-collapse: collapse; font-size: .95rem; }
    .tabela-painel th, .tabela-painel td { padding: .45rem .6rem; text-align: right; border-bottom: 1px solid var(--soft); }
    .tabela-painel th:first-child, .tabela-painel td:first-child { text-align: left; }
  `],
  template: `<section class="surface-panel" aria-labelledby="titulo-painel">
    <h2 id="titulo-painel">Painel de pontos</h2>
    <form class="form-grid" (ngSubmit)="carregar()">
      <label>De <input type="date" name="de" [(ngModel)]="de"></label>
      <label>Até <input type="date" name="ate" [(ngModel)]="ate"></label>
      <div class="form-actions"><button class="button ghost" type="submit" [disabled]="carregando()">Atualizar</button>
        @if (painel(); as p) { <a class="button ghost" [href]="csv(estabelecimentoId(), p.de, p.ate)" download>Baixar
          lançamentos do período (CSV)</a> }</div>
    </form>
    @if (erro()) { <p class="notice error" role="alert">{{ erro() }}</p> }
    @if (painel(); as p) {
      <div class="cartoes">
        @for (c of cartoes(); track c.rotulo) {
          <article><span class="status">{{ c.rotulo }}</span><strong>{{ c.valor }}</strong>
            <span class="muted-copy">{{ c.detalhe }}</span></article>
        }
      </div>

      <h3>Situação de agora</h3>
      <ul>@for (l of situacao(); track $index) { <li>{{ l }}</li> }</ul>
      @if (p.agora.maioresSaldos.length) {
        <p class="status">Maiores saldos</p>
        <ol>@for (s of p.agora.maioresSaldos; track s.clienteId) { <li>{{ s.clienteNome }}: {{ pontosDe(s.saldo) }}</li> }</ol>
      }

      <h3>Pontos creditados por dia</h3>
      <ul class="barras" aria-label="Pontos creditados por dia">
        @for (b of barras(); track b.rotulo) {
          <li><span class="status">{{ b.rotulo }}</span>
            <span><span class="barra" [style.width.%]="b.largura" [style.display]="b.valor ? 'block' : 'none'"></span></span>
            <span class="valor">{{ b.texto }}</span></li>
        }
      </ul>

      @if (dias().length) {
        <div class="tabela-painel"><table>
          <caption class="status">Dias com lançamentos (dia local de {{ p.fusoHorario }})</caption>
          <thead><tr><th>Dia</th><th>Creditados</th><th>Estornados</th><th>Expirados</th><th>Debitados</th></tr></thead>
          <tbody>
            @for (d of dias(); track d.data) {
              <tr><td>{{ curto(d.data) }}</td><td>{{ d.movimento.creditados }}</td><td>{{ d.movimento.estornados }}</td>
                <td>{{ d.movimento.expirados }}</td><td>{{ d.movimento.debitados }}</td></tr>
            }
          </tbody>
        </table></div>
      } @else {
        <p class="muted-copy">Nenhum lançamento no período.</p>
      }
    }
  </section>`
})
export class FidelidadePainelComponent implements OnInit {
  private readonly api = inject(FidelidadeRegrasApi);

  readonly estabelecimentoId = input.required<number>();

  readonly painel = signal<PainelDePontos | null>(null);
  readonly erro = signal<string | null>(null);
  readonly carregando = signal(false);
  readonly cartoes = computed(() => { const p = this.painel(); return p ? cartoesDoPainel(p.total) : []; });
  readonly situacao = computed(() => { const p = this.painel(); return p ? linhasDaSituacao(p.agora) : []; });
  readonly barras = computed(() => barrasDosCreditos(this.painel()?.porDia ?? []));
  readonly dias = computed(() => diasComMovimento(this.painel()?.porDia ?? []));
  de = '';
  ate = '';

  readonly curto = diaCurto;
  readonly pontosDe = pontos;
  readonly csv = urlDosLancamentosCsv;

  ngOnInit(): void {
    const periodo = periodoPadraoDoImpacto(new Date());
    this.de = periodo.de;
    this.ate = periodo.ate;
    this.carregar();
  }

  carregar(): void {
    const erroDoPeriodo = erroDoPeriodoDoImpacto(this.de, this.ate);
    if (erroDoPeriodo) {
      this.erro.set(erroDoPeriodo);
      return;
    }
    this.erro.set(null);
    this.carregando.set(true);
    this.api.painel(this.estabelecimentoId(), this.de, this.ate).subscribe({
      next: painel => { this.carregando.set(false); this.painel.set(painel); },
      error: erro => {
        this.carregando.set(false);
        this.erro.set(mensagemDaApi(erro, 'Não foi possível carregar o painel de pontos.'));
      }
    });
  }
}
