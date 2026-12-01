import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { mensagemDaApi, pontos } from './fidelidade-apresentacao';
import { CarteiraDePontos, FILTROS_DO_EXTRATO, FormularioDeAjuste, PaginaDeCarteiras, PaginaDoExtrato,
  TipoDeLancamento, agruparPorDia, ajusteVazio, avisoDeVencimento, descricaoDoLancamento, errosDoAjuste,
  mensagemDoAjuste, pedidoDoAjuste, pontosDoLancamento, rotuloDoTipo, textoDaPagina, textoDoSaldo,
  urlDoExtratoCsv, vencimentoDoLancamento } from './fidelidade-carteiras';
import { FidelidadeRegrasApi } from './fidelidade-regras.service';

/**
 * Carteiras dos clientes do estabelecimento: busca pelo nome, extrato
 * paginado com filtro por tipo e ajuste manual pelo gestor do programa.
 */
@Component({
  selector: 'app-fidelidade-carteiras', standalone: true, imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .carteiras { list-style: none; padding: 0; display: grid; gap: .4rem; }
    .carteiras button { width: 100%; display: flex; justify-content: space-between; gap: 1rem; text-align: left; }
    .carteiras button[aria-pressed="true"] { border-color: var(--accent, currentColor); }
    .lancamentos { list-style: none; padding: 0; display: grid; gap: .5rem; }
    .lancamentos li { display: grid; grid-template-columns: auto 1fr auto; gap: .25rem .75rem; align-items: baseline;
      border-bottom: 1px solid var(--soft); padding-bottom: .5rem; }
    .lancamentos .valor { font-weight: 600; text-align: right; white-space: nowrap; }
    .badge-credito { background: #d9ecdf; color: #295f42; }
    .badge-debito { background: #f0dcae; }
    .badge-estorno { background: #f4e4e4; color: #8f2435; }
    .badge-expiracao { background: var(--soft); color: var(--muted); }
    .paginacao { display: flex; align-items: center; gap: .75rem; flex-wrap: wrap; }
  `],
  template: `<section class="surface-panel" aria-labelledby="titulo-carteiras">
    <h2 id="titulo-carteiras">Carteiras dos clientes</h2>
    <form class="form-grid" role="search" (ngSubmit)="buscar(0)">
      <label>Nome do cliente <input type="search" name="busca" maxlength="120" [(ngModel)]="busca"></label>
      <div class="form-actions"><button class="button ghost" type="submit">Buscar</button></div>
    </form>
    @if (erro()) { <p class="notice error" role="alert">{{ erro() }}</p> }
    @if (carteiras(); as pagina) {
      @if (pagina.itens.length === 0) {
        <p class="muted-copy">Nenhuma carteira encontrada. Os clientes ganham pontos quando um atendimento é
          registrado como realizado.</p>
      } @else {
        <ul class="carteiras">
          @for (c of pagina.itens; track c.clienteId) {
            <li><button class="button ghost" type="button" [attr.aria-pressed]="c.clienteId === selecionada()?.clienteId"
              (click)="abrir(c)"><span>{{ c.clienteNome }}</span><span>{{ pontosDe(c.saldo) }}</span></button></li>
          }
        </ul>
        <div class="paginacao">
          <span class="status">{{ textoPagina(pagina, 'carteira', 'carteiras') }}</span>
          @if (pagina.pagina > 0) { <button class="button ghost" type="button" (click)="buscar(pagina.pagina - 1)">Anteriores</button> }
          @if (pagina.pagina + 1 < pagina.totalPaginas) {
            <button class="button ghost" type="button" (click)="buscar(pagina.pagina + 1)">Próximas</button>
          }
        </div>
      }
    }

    @if (extrato(); as e) {
      <article aria-labelledby="titulo-extrato">
        <h3 id="titulo-extrato">Extrato de {{ e.carteira.clienteNome }}</h3>
        <p><strong>Saldo: {{ saldo(e.carteira.saldo) }}</strong>
          @if (e.carteira.clienteId !== null) {
            · <a [href]="csv(estabelecimentoId(), e.carteira.clienteId)" download>Baixar extrato (CSV)</a>
          }</p>
        @if (aviso(e.carteira); as a) { <p class="notice">{{ a }}</p> }
        <label>Mostrar <select [ngModel]="filtro()" (ngModelChange)="filtrar($event)" name="filtro">
          @for (f of filtros; track f.valor) { <option [value]="f.valor">{{ f.texto }}</option> }
        </select></label>
        @for (grupo of dias(); track grupo.dia) {
          <h4>{{ grupo.dia }}</h4>
          <ul class="lancamentos">
            @for (l of grupo.itens; track l.id) {
              <li>
                <span [class]="'badge ' + tipo(l.tipo).classe">{{ tipo(l.tipo).texto }}</span>
                <span>{{ descricao(l) }} @if (vencimento(l); as v) { <span class="status">· {{ v }}</span> }</span>
                <span class="valor">{{ sinal(l.pontos) }}<br><span class="status">saldo {{ pontosDe(l.saldoApos) }}</span></span>
              </li>
            }
          </ul>
        } @empty { <p class="muted-copy">Nenhum lançamento.</p> }
        <div class="paginacao">
          <span class="status">{{ textoPagina(e, 'lançamento', 'lançamentos') }}</span>
          @if (e.pagina > 0) { <button class="button ghost" type="button" (click)="carregarExtrato(e.pagina - 1)">Mais novos</button> }
          @if (e.pagina + 1 < e.totalPaginas) {
            <button class="button ghost" type="button" (click)="carregarExtrato(e.pagina + 1)">Mais antigos</button>
          }
        </div>

        @if (gestor()) {
          <form class="form-grid" aria-label="Ajuste manual" (ngSubmit)="ajustar(e.carteira.saldo)">
            <label>Ajuste <select name="tipo" [(ngModel)]="ajuste.tipo">
              <option value="CREDITO">Creditar pontos</option><option value="DEBITO">Debitar pontos</option>
            </select></label>
            <label>Pontos <input type="number" name="pontos" min="1" max="100000" step="1" [(ngModel)]="ajuste.pontos"></label>
            <label>Motivo <input type="text" name="motivo" maxlength="500" [(ngModel)]="ajuste.motivo"></label>
            <div class="form-actions"><button class="button primary" type="submit" [disabled]="ajustando()">Lançar ajuste</button></div>
          </form>
          @for (m of errosDoAjuste(); track m) { <p class="notice error" role="alert">{{ m }}</p> }
          @if (ajusteFeito()) { <p class="notice" role="status">{{ ajusteFeito() }}</p> }
        }
      </article>
    }
  </section>`
})
export class FidelidadeCarteirasComponent implements OnInit {
  private readonly api = inject(FidelidadeRegrasApi);

  readonly estabelecimentoId = input.required<number>();
  readonly gestor = input(false);

  readonly carteiras = signal<PaginaDeCarteiras | null>(null);
  readonly selecionada = signal<CarteiraDePontos | null>(null);
  readonly extrato = signal<PaginaDoExtrato | null>(null);
  readonly filtro = signal<TipoDeLancamento | ''>('');
  readonly erro = signal<string | null>(null);
  readonly ajustando = signal(false);
  readonly errosDoAjuste = signal<string[]>([]);
  readonly ajusteFeito = signal<string | null>(null);
  readonly dias = computed(() => agruparPorDia(this.extrato()?.itens ?? []));
  busca = '';
  ajuste: FormularioDeAjuste = ajusteVazio();

  readonly filtros = FILTROS_DO_EXTRATO;
  readonly tipo = rotuloDoTipo;
  readonly descricao = descricaoDoLancamento;
  readonly vencimento = vencimentoDoLancamento;
  readonly sinal = pontosDoLancamento;
  readonly saldo = textoDoSaldo;
  readonly aviso = avisoDeVencimento;
  readonly textoPagina = textoDaPagina;
  readonly pontosDe = pontos;
  readonly csv = urlDoExtratoCsv;

  ngOnInit(): void {
    this.buscar(0);
  }

  buscar(pagina: number): void {
    this.erro.set(null);
    this.api.carteiras(this.estabelecimentoId(), this.busca, pagina).subscribe({
      next: carteiras => this.carteiras.set(carteiras),
      error: erro => this.erro.set(mensagemDaApi(erro, 'Não foi possível buscar as carteiras.'))
    });
  }

  abrir(carteira: CarteiraDePontos): void {
    this.selecionada.set(carteira);
    this.filtro.set('');
    this.ajuste = ajusteVazio();
    this.errosDoAjuste.set([]);
    this.ajusteFeito.set(null);
    this.carregarExtrato(0);
  }

  filtrar(tipo: TipoDeLancamento | ''): void {
    this.filtro.set(tipo);
    this.carregarExtrato(0);
  }

  carregarExtrato(pagina: number): void {
    const cliente = this.selecionada()?.clienteId;
    if (cliente === null || cliente === undefined) { return; }
    this.api.extrato(this.estabelecimentoId(), cliente, pagina, this.filtro()).subscribe({
      next: extrato => this.extrato.set(extrato),
      error: erro => this.erro.set(mensagemDaApi(erro, 'Não foi possível carregar o extrato.'))
    });
  }

  ajustar(saldo: number): void {
    const cliente = this.selecionada()?.clienteId;
    const erros = errosDoAjuste(this.ajuste, saldo);
    this.errosDoAjuste.set(erros);
    this.ajusteFeito.set(null);
    if (erros.length || cliente === null || cliente === undefined) { return; }
    this.ajustando.set(true);
    this.api.ajustar(this.estabelecimentoId(), cliente, pedidoDoAjuste(this.ajuste)).subscribe({
      next: lancamento => {
        this.ajustando.set(false);
        this.ajuste = ajusteVazio();
        this.ajusteFeito.set(mensagemDoAjuste(lancamento));
        this.carregarExtrato(0);
        this.buscar(this.carteiras()?.pagina ?? 0);
      },
      error: erro => {
        this.ajustando.set(false);
        this.errosDoAjuste.set([mensagemDaApi(erro, 'Não foi possível lançar o ajuste.')]);
      }
    });
  }
}
