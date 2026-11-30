import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { BarraGrafico, PontoGrafico, descricaoGrafico, montarGrafico } from './grafico-barras';

/**
 * Colunas de uma série de taxas (0 a 100%). Cada coluna mostra o valor ao
 * passar o mouse ou com o foco do teclado; a tabela da seção traz os mesmos
 * números para quem não usa o gráfico.
 */
@Component({
  selector: 'app-grafico-barras', standalone: true, changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    :host { display: block; --serie: #a3445f; }
    svg { width: 100%; height: auto; display: block; overflow: visible; }
    .grade { stroke: var(--line); stroke-width: 1; }
    .eixo { fill: var(--muted); font-size: 11px; }
    .valor { fill: var(--ink); font-size: 11px; font-weight: 600; }
    .coluna { fill: var(--serie); }
    .alvo { fill: transparent; cursor: default; outline: none; }
    .alvo:focus-visible { stroke: var(--ink); stroke-width: 1; }
    g.ativa .coluna { fill: #b85a74; }
    .leitura { min-height: 1.4rem; margin: 0 0 .25rem; color: var(--ink); }
  `],
  template: `
    <p class="leitura" aria-live="polite">@if (ativa(); as b) { <strong>{{ b.texto }}</strong> · {{ b.rotulo }} }</p>
    <svg [attr.viewBox]="'0 0 ' + grafico().largura + ' ' + grafico().altura" role="img"
      [attr.aria-label]="descricao()" preserveAspectRatio="xMidYMid meet">
      @for (g of grafico().grades; track g.rotulo) {
        <line class="grade" [attr.x1]="grafico().esquerda" [attr.x2]="grafico().direita" [attr.y1]="g.y" [attr.y2]="g.y" />
        <text class="eixo" [attr.x]="grafico().esquerda - 6" [attr.y]="g.y + 4" text-anchor="end">{{ g.rotulo }}</text>
      }
      @for (b of grafico().barras; track b.rotulo + $index) {
        <g [class.ativa]="ativa() === b">
          @if (b.caminho) { <path class="coluna" [attr.d]="b.caminho" /> }
          @if (b.destaque) {
            <text class="valor" [attr.x]="b.centro" [attr.y]="b.topo - 5" text-anchor="middle">{{ b.texto }}</text>
          }
          @if (b.mostrarRotulo) {
            <text class="eixo" [attr.x]="b.centro" [attr.y]="grafico().base + 16" text-anchor="middle">{{ b.rotulo }}</text>
          }
          <rect class="alvo" tabindex="0" role="img" [attr.aria-label]="b.rotulo + ': ' + b.texto"
            [attr.x]="b.faixaX" [attr.y]="0" [attr.width]="b.faixaLargura" [attr.height]="grafico().base"
            (pointerenter)="ativa.set(b)" (pointerleave)="ativa.set(null)"
            (focus)="ativa.set(b)" (blur)="ativa.set(null)" />
        </g>
      }
    </svg>
  `
})
export class GraficoBarrasComponent {
  readonly titulo = input.required<string>();
  readonly pontos = input.required<PontoGrafico[]>();
  readonly grafico = computed(() => montarGrafico(this.pontos()));
  readonly descricao = computed(() => descricaoGrafico(this.titulo(), this.pontos()));
  readonly ativa = signal<BarraGrafico | null>(null);
}
