import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { mensagemDaApi } from './fidelidade-apresentacao';
import { PRAZOS_DE_VENCIMENTO, PontosAVencer, linhaDoVencimento, resumoDosVencimentos, telefoneLegivel,
  textoDaPagina } from './fidelidade-carteiras';
import { FidelidadeRegrasApi } from './fidelidade-regras.service';

/** Clientes com pontos que vencem nos próximos dias, para a equipe avisar. */
@Component({
  selector: 'app-fidelidade-vencimentos', standalone: true, imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .vencimentos { list-style: none; padding: 0; display: grid; gap: .5rem; }
    .vencimentos li { display: flex; justify-content: space-between; gap: 1rem; flex-wrap: wrap;
      border-bottom: 1px solid var(--soft); padding-bottom: .5rem; }
    .paginacao { display: flex; align-items: center; gap: .75rem; flex-wrap: wrap; }
  `],
  template: `<section class="surface-panel" aria-labelledby="titulo-vencimentos">
    <h2 id="titulo-vencimentos">Pontos a vencer</h2>
    <label>Vencem nos próximos <select name="prazo" [ngModel]="dias()" (ngModelChange)="mudarPrazo(+$event)">
      @for (p of prazos; track p) { <option [value]="p">{{ p }} dias</option> }
    </select></label>
    @if (erro()) { <p class="notice error" role="alert">{{ erro() }}</p> }
    @if (lista(); as l) {
      <p aria-live="polite"><strong>{{ resumo(l) }}</strong></p>
      @if (l.itens.length) {
        <ul class="vencimentos">
          @for (c of l.itens; track c.clienteId) {
            <li><span><strong>{{ c.clienteNome }}</strong>
                @if (telefone(c.telefoneContato); as t) { <span class="status"> · {{ t }}</span> }</span>
              <span>{{ linha(c) }}</span></li>
          }
        </ul>
        @if (l.totalPaginas > 1) {
          <div class="paginacao">
            <span class="status">{{ textoPagina(l, 'cliente', 'clientes') }}</span>
            @if (l.pagina > 0) { <button class="button ghost" type="button" (click)="carregar(l.pagina - 1)">Anteriores</button> }
            @if (l.pagina + 1 < l.totalPaginas) {
              <button class="button ghost" type="button" (click)="carregar(l.pagina + 1)">Próximos</button>
            }
          </div>
        }
      }
    }
  </section>`
})
export class FidelidadeVencimentosComponent implements OnInit {
  private readonly api = inject(FidelidadeRegrasApi);

  readonly estabelecimentoId = input.required<number>();

  readonly dias = signal(30);
  readonly lista = signal<PontosAVencer | null>(null);
  readonly erro = signal<string | null>(null);

  readonly prazos = PRAZOS_DE_VENCIMENTO;
  readonly resumo = resumoDosVencimentos;
  readonly telefone = telefoneLegivel;
  readonly linha = linhaDoVencimento;
  readonly textoPagina = textoDaPagina;

  ngOnInit(): void {
    this.carregar(0);
  }

  mudarPrazo(dias: number): void {
    this.dias.set(dias);
    this.carregar(0);
  }

  carregar(pagina: number): void {
    this.erro.set(null);
    this.api.vencimentos(this.estabelecimentoId(), this.dias(), pagina).subscribe({
      next: lista => this.lista.set(lista),
      error: erro => this.erro.set(mensagemDaApi(erro, 'Não foi possível carregar os pontos a vencer.'))
    });
  }
}
