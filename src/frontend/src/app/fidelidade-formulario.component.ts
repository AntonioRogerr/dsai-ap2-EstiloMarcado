import { ChangeDetectionStrategy, Component, computed, effect, inject, input, output, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { BonusNoFormulario, FormularioDeRegra, OpcaoDoCatalogo, bonusVazio } from './fidelidade-regras';
import { FidelidadeRegrasApi, VariacaoParaBonus } from './fidelidade-regras.service';
import { errosDoFormulario, LIMITE_MOTIVO, MAXIMO_BONUS } from './fidelidade-validacao';

/**
 * Formulário de uma nova versão. O objeto do formulário pertence à página,
 * que o usa também na simulação e no impacto; cada mudança é avisada por
 * `alterado`.
 */
@Component({
  selector: 'app-fidelidade-formulario', standalone: true, imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .bonus-linha { display: grid; grid-template-columns: 1fr 2fr 2fr 1fr auto; gap: .6rem; align-items: end; }
    .bonus-lista { display: grid; gap: .6rem; margin: .6rem 0; }
    .sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
    @media (max-width: 720px) { .bonus-linha { grid-template-columns: 1fr; } }
  `],
  template: `<form (ngSubmit)="tentarEnviar()" (input)="alterado.emit()" (change)="alterado.emit()">
    <fieldset class="form-grid">
      <legend class="sr-only">Início e situação</legend>
      <label class="checkbox-line"><input type="checkbox" name="comecarAgora" [(ngModel)]="formulario().comecarAgora">
        Começar agora</label>
      @if (!formulario().comecarAgora) {
        <label>Começa em <input type="datetime-local" name="vigenteDesde" [(ngModel)]="formulario().vigenteDesde"></label>
      }
      <label>Programa <select name="programaAtivo" [(ngModel)]="formulario().programaAtivo">
        <option [ngValue]="true">Ativo: dá pontos</option>
        <option [ngValue]="false">Pausado: nenhum ponto</option>
      </select></label>
    </fieldset>

    @if (formulario().programaAtivo) {
      <fieldset class="form-grid">
        <legend>Pontos</legend>
        <label>Por atendimento realizado
          <input type="number" name="pontosPorAtendimento" min="0" step="1" [(ngModel)]="formulario().pontosPorAtendimento"></label>
        <label>Pontos por faixa de valor
          <input type="number" name="pontosPorFaixa" min="0" step="1" [(ngModel)]="formulario().pontosPorFaixa"></label>
        <label>Valor da faixa (R$)
          <input type="number" name="valorDaFaixa" min="0.01" step="0.01" [(ngModel)]="formulario().valorDaFaixa"></label>
        <label>Teto por atendimento
          <input type="number" name="limitePorAtendimento" min="1" step="1" [(ngModel)]="formulario().limitePorAtendimento"></label>
      </fieldset>
      <p class="field-help">Só faixas completas contam: com 1 ponto a cada R$ 10,00, um atendimento de R$ 59,90 vale 5.</p>

      <fieldset>
        <legend>Bônus por serviço ou variação</legend>
        <p class="field-help">O bônus mais específico vale sozinho: o da variação, senão o do serviço, senão o da
          categoria do serviço.</p>
        <div class="bonus-lista">
          @for (b of formulario().bonus; track $index; let i = $index) {
            <div class="bonus-linha">
              <label>Vale para <select [name]="'alvo' + i" [(ngModel)]="b.alvo" (ngModelChange)="trocarAlvo(b)">
                <option value="SERVICO">Serviço</option><option value="CATEGORIA">Categoria</option>
              </select></label>
              @if (b.alvo === 'CATEGORIA') {
                <label>Categoria <select [name]="'categoria' + i" [(ngModel)]="b.categoriaId">
                  <option [ngValue]="null">Escolha…</option>
                  @for (c of categorias(); track c.id) { <option [ngValue]="c.id">{{ c.nome }}</option> }
                </select></label>
                <span></span>
              } @else {
                <label>Serviço <select [name]="'servico' + i" [(ngModel)]="b.servicoId" (ngModelChange)="trocarServico(b)">
                  <option [ngValue]="null">Escolha…</option>
                  @for (s of servicos(); track s.id) { <option [ngValue]="s.id">{{ s.nome }}</option> }
                </select></label>
                <label>Variação <select [name]="'variacao' + i" [(ngModel)]="b.variacaoId" [disabled]="!b.servicoId">
                  <option [ngValue]="null">Qualquer variação</option>
                  @for (v of variacoesDe(b.servicoId); track v.id) { <option [ngValue]="v.id">{{ v.nome }}</option> }
                </select></label>
              }
              <label>Pontos <input type="number" [name]="'pontos' + i" min="1" step="1" [(ngModel)]="b.pontos"></label>
              <button class="button ghost" type="button" (click)="removerBonus(i)"
                [attr.aria-label]="'Remover bônus ' + (i + 1)">Remover</button>
            </div>
          }
        </div>
        <button class="button ghost" type="button" [disabled]="formulario().bonus.length >= maximoBonus"
          (click)="adicionarBonus()">Adicionar bônus</button>
      </fieldset>
    }

    <label>Motivo (aparece no histórico)
      <textarea name="motivo" rows="2" [maxlength]="limiteMotivo" [(ngModel)]="formulario().motivo"></textarea></label>

    @if (tentou() && erros().length) {
      <ul class="notice error" role="alert">@for (e of erros(); track e) { <li>{{ e }}</li> }</ul>
    }
    @if (erroDaApi()) { <p class="notice error" role="alert">{{ erroDaApi() }}</p> }
    <div class="form-actions">
      <button class="button primary" type="submit" [disabled]="enviando()">
        {{ enviando() ? 'Publicando…' : 'Publicar versão' }}</button>
    </div>
  </form>`
})
export class FidelidadeFormularioComponent {
  private readonly api = inject(FidelidadeRegrasApi);

  readonly formulario = input.required<FormularioDeRegra>();
  readonly servicos = input<OpcaoDoCatalogo[]>([]);
  readonly categorias = input<OpcaoDoCatalogo[]>([]);
  readonly enviando = input(false);
  readonly erroDaApi = input<string | null>(null);
  /** Muda a cada alteração do formulário, para a página recalcular o que depende dele. */
  readonly revisao = input(0);
  readonly alterado = output<void>();
  readonly enviar = output<void>();

  readonly maximoBonus = MAXIMO_BONUS;
  readonly limiteMotivo = LIMITE_MOTIVO;
  readonly tentou = signal(false);
  private readonly variacoes = signal<Record<number, VariacaoParaBonus[]>>({});
  private readonly buscando = new Set<number>();
  readonly erros = computed(() => { this.revisao(); return errosDoFormulario(this.formulario(), new Date()); });

  variacoesDe(servicoId: number | null): VariacaoParaBonus[] {
    return servicoId ? this.variacoes()[servicoId] ?? [] : [];
  }

  adicionarBonus(): void {
    this.formulario().bonus.push(bonusVazio());
    this.alterado.emit();
  }

  removerBonus(indice: number): void {
    this.formulario().bonus.splice(indice, 1);
    this.alterado.emit();
  }

  constructor() {
    // Busca as variações de cada serviço citado, inclusive nos bônus copiados de uma versão.
    effect(() => {
      this.revisao();
      const servicos = this.formulario().bonus.map(b => b.servicoId).filter((id): id is number => id !== null);
      untracked(() => servicos.forEach(id => this.carregarVariacoes(id)));
    });
  }

  /** Ao trocar entre serviço e categoria, o alvo anterior deixa de valer. */
  trocarAlvo(bonus: BonusNoFormulario): void {
    bonus.servicoId = null;
    bonus.variacaoId = null;
    bonus.categoriaId = null;
  }

  /** Ao trocar o serviço, a variação escolhida deixa de valer. */
  trocarServico(bonus: BonusNoFormulario): void {
    bonus.variacaoId = null;
    if (bonus.servicoId) { this.carregarVariacoes(bonus.servicoId); }
  }

  private carregarVariacoes(servicoId: number): void {
    if (this.variacoes()[servicoId] || this.buscando.has(servicoId)) { return; }
    this.buscando.add(servicoId);
    this.api.variacoes(servicoId).subscribe({
      next: lista => this.variacoes.update(atual => ({ ...atual, [servicoId]: lista })),
      error: () => this.variacoes.update(atual => ({ ...atual, [servicoId]: [] }))
    });
  }

  tentarEnviar(): void {
    this.tentou.set(true);
    if (this.erros().length === 0) { this.enviar.emit(); }
  }
}
