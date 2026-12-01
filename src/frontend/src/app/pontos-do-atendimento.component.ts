import { ChangeDetectionStrategy, Component, effect, inject, input, signal } from '@angular/core';
import { PontosDoAtendimentoNaCarteira, linhasDosLancamentosDoAtendimento,
  textoDosPontosDoAtendimento } from './fidelidade-carteiras';
import { FidelidadeRegrasApi } from './fidelidade-regras.service';

/**
 * Pontos de fidelidade de um atendimento no histórico: o que entrou na
 * carteira do cliente e os lançamentos. Recarrega quando o atendimento muda,
 * por exemplo depois de registrar ou corrigir o comparecimento.
 */
@Component({
  selector: 'app-pontos-do-atendimento', standalone: true, changeDetection: ChangeDetectionStrategy.OnPush,
  template: `@if (pontos(); as p) {
    <div class="pontos-do-atendimento" aria-live="polite">
      <p><strong>Pontos de fidelidade:</strong> {{ texto(p) }}</p>
      @if (p.lancamentos.length) {
        <ul class="muted-copy">@for (l of linhas(p); track $index) { <li>{{ l }}</li> }</ul>
      }
    </div>
  }`
})
export class PontosDoAtendimentoComponent {
  private readonly api = inject(FidelidadeRegrasApi);

  /** Id do atendimento e uma marca que muda a cada recarga do atendimento. */
  readonly atendimentoId = input.required<number>();
  readonly versao = input<unknown>(null);

  readonly pontos = signal<PontosDoAtendimentoNaCarteira | null>(null);
  readonly texto = textoDosPontosDoAtendimento;
  readonly linhas = linhasDosLancamentosDoAtendimento;

  constructor() {
    effect(() => {
      const id = this.atendimentoId();
      this.versao();
      this.api.pontosDoAtendimento(id).subscribe({
        next: pontos => this.pontos.set(pontos),
        error: () => this.pontos.set(null)
      });
    });
  }
}
