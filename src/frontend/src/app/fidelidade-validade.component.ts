import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { instanteNaHoraLocal, mensagemDaApi } from './fidelidade-apresentacao';
import { ValidadeDosPontos, textoDaValidade, validadeDoCampo } from './fidelidade-carteiras';
import { FidelidadeRegrasApi } from './fidelidade-regras.service';

/** Validade dos pontos do estabelecimento: a equipe vê, o gestor do programa altera. */
@Component({
  selector: 'app-fidelidade-validade', standalone: true, imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="surface-panel" aria-labelledby="titulo-validade">
    <h2 id="titulo-validade">Validade dos pontos</h2>
    @if (validade(); as v) {
      <p><strong>{{ texto(v) }}</strong></p>
      @if (v.atualizadaEm) {
        <p class="status">Alterada por {{ v.atualizadaPor }} em {{ instante(v.atualizadaEm) }}</p>
      }
    } @else if (erro()) {
      <p class="notice error" role="alert">{{ erro() }}</p>
    } @else {
      <p class="muted-copy">Carregando…</p>
    }
    @if (gestor()) {
      <form class="form-grid" (ngSubmit)="salvar()">
        <label>Dias de validade
          <input type="number" name="dias" min="1" max="1825" step="1" placeholder="Não vencem"
            [(ngModel)]="campo" (ngModelChange)="mensagem.set(null)">
        </label>
        <div class="form-actions">
          <button class="button primary" type="submit" [disabled]="salvando()">Salvar validade</button>
        </div>
      </form>
      <p class="muted-copy">A mudança vale para os créditos feitos depois dela. Pontos já creditados mantêm o
        vencimento que tinham.</p>
      @if (mensagem(); as m) {
        <p class="notice" [class.error]="m.erro" [attr.role]="m.erro ? 'alert' : 'status'">{{ m.texto }}</p>
      }
    }
  </section>`
})
export class FidelidadeValidadeComponent implements OnInit {
  private readonly api = inject(FidelidadeRegrasApi);

  readonly estabelecimentoId = input.required<number>();
  readonly gestor = input(false);

  readonly validade = signal<ValidadeDosPontos | null>(null);
  readonly erro = signal<string | null>(null);
  readonly salvando = signal(false);
  readonly mensagem = signal<{ texto: string; erro: boolean } | null>(null);
  campo = '';

  readonly texto = textoDaValidade;
  readonly instante = instanteNaHoraLocal;

  ngOnInit(): void {
    this.api.validade(this.estabelecimentoId()).subscribe({
      next: validade => this.mostrar(validade),
      error: erro => this.erro.set(mensagemDaApi(erro, 'Não foi possível carregar a validade dos pontos.'))
    });
  }

  salvar(): void {
    const lido = validadeDoCampo(String(this.campo ?? ''));
    if ('erro' in lido) {
      this.mensagem.set({ texto: lido.erro, erro: true });
      return;
    }
    this.salvando.set(true);
    this.api.alterarValidade(this.estabelecimentoId(), lido.dias).subscribe({
      next: validade => {
        this.salvando.set(false);
        this.mostrar(validade);
        this.mensagem.set({ texto: 'Validade salva.', erro: false });
      },
      error: erro => {
        this.salvando.set(false);
        this.mensagem.set({ texto: mensagemDaApi(erro, 'Não foi possível salvar a validade.'), erro: true });
      }
    });
  }

  private mostrar(validade: ValidadeDosPontos): void {
    this.validade.set(validade);
    this.erro.set(null);
    this.campo = validade.dias === null ? '' : String(validade.dias);
  }
}
