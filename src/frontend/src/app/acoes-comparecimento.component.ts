import { Component, inject, input, output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Agendamento, AgendamentoApi } from './agendamento.service';
import { LIMITE_TEXTO, RegistroDoAtendimento, textoPrazoCorrecao } from './comparecimento-acoes';
import { ControleComparecimento, Desfecho } from './comparecimento-controle';

/**
 * Ações de comparecimento de um atendimento, usadas na agenda do profissional,
 * na agenda da recepção e na lista de pendentes. A regra fica em
 * `ControleComparecimento`; aqui só a apresentação.
 */
@Component({
  selector: 'app-acoes-comparecimento',
  standalone: true,
  imports: [FormsModule],
  styles: [`
    .acoes-comparecimento { display: grid; gap: .6rem; }
    .acoes-comparecimento label { display: grid; gap: .3rem; }
    .acoes-comparecimento textarea { min-height: 4.5rem; resize: vertical; }
    .confirmacao-falta { border-left: 4px solid #8f2435; padding: .5rem .75rem; background: #f8ecee; }
    .erro-campo { color: #8f2435; }
  `],
  template: `
    <div class="acoes-comparecimento" [attr.aria-busy]="controle.enviando">
      @if (acoes().registrar) {
        @if (controle.etapa === 'confirmando-falta' || (controle.enviando && emConfirmacao)) {
          <div class="confirmacao-falta" role="group" aria-label="Confirmar falta">
            <p><strong>Registrar falta?</strong> A falta fica no histórico do cliente e pode ser
              corrigida dentro do prazo.</p>
            <label>Observação (opcional)
              <input [(ngModel)]="controle.observacao" [maxlength]="limite" [disabled]="controle.enviando"
                placeholder="Ex.: não avisou"></label>
            <div class="form-actions">
              <button class="button primary" type="button" [disabled]="controle.enviando"
                (click)="confirmarFalta()">{{ controle.enviando ? 'Registrando…' : 'Confirmar falta' }}</button>
              <button class="button ghost" type="button" [disabled]="controle.enviando"
                (click)="controle.cancelar()">Voltar</button>
            </div>
          </div>
        } @else {
          <label>Observação (opcional)
            <input [(ngModel)]="controle.observacao" [maxlength]="limite" [disabled]="controle.enviando"
              placeholder="Ex.: chegou 10 minutos atrasado"></label>
          <div class="form-actions">
            <button class="button primary" type="button" [disabled]="controle.enviando"
              (click)="controle.compareceu(item())">{{ controle.enviando ? 'Registrando…' : 'Compareceu' }}</button>
            <button class="button ghost" type="button" [disabled]="controle.enviando"
              (click)="pedirFalta()">Faltou</button>
          </div>
        }
      } @else if (acoes().corrigir) {
        @if (controle.etapa === 'corrigindo' || controle.enviando) {
          <label>Motivo da correção
            <textarea [(ngModel)]="controle.motivo" [maxlength]="limite" [disabled]="controle.enviando"
              placeholder="Explique por que o registro está errado"></textarea></label>
          @if (controle.erroMotivo && controle.motivo) { <small class="erro-campo">{{ controle.erroMotivo }}</small> }
          <div class="form-actions">
            <button class="button primary" type="button" [disabled]="controle.enviando || !!controle.erroMotivo"
              (click)="controle.enviarCorrecao(item())">
              {{ controle.enviando ? 'Corrigindo…' : 'Corrigir para ' + rotulo() }}</button>
            <button class="button ghost" type="button" [disabled]="controle.enviando"
              (click)="controle.cancelar()">Cancelar</button>
          </div>
        } @else {
          <p class="muted-copy">{{ prazo() }}</p>
          <div class="form-actions">
            <button class="button ghost" type="button" (click)="controle.abrirCorrecao(item())">Corrigir registro</button>
          </div>
        }
      } @else if (acoes().prazoEncerrado) {
        <p class="muted-copy">O prazo para corrigir este registro acabou.</p>
      }
      @if (controle.erro) { <p class="notice error" role="alert">{{ controle.erro }}</p> }
      @if (controle.sucesso) { <p class="notice success" role="status">{{ controle.sucesso }}</p> }
    </div>
  `
})
export class AcoesComparecimentoComponent {
  readonly item = input.required<RegistroDoAtendimento>();
  /** Fuso da filial, para mostrar o prazo de correção no horário do salão. */
  readonly fuso = input('America/Sao_Paulo');
  readonly concluido = output<Desfecho<Agendamento>>();
  readonly limite = LIMITE_TEXTO;
  readonly controle = new ControleComparecimento<Agendamento>(inject(AgendamentoApi),
    desfecho => { this.emConfirmacao = false; this.concluido.emit(desfecho); });
  /** A falta em envio veio da confirmação: mantém o bloco de confirmação visível. */
  emConfirmacao = false;

  acoes() { return this.controle.acoes(this.item()); }

  rotulo(): string {
    const para = this.acoes().correcaoPara;
    return para === 'REALIZADO' ? 'comparecimento' : 'falta';
  }

  prazo(): string { return textoPrazoCorrecao(this.item().corrigivelAte, this.fuso()); }

  pedirFalta(): void { this.controle.pedirFalta(this.item()); }

  confirmarFalta(): void {
    this.emConfirmacao = true;
    this.controle.confirmarFalta(this.item());
    if (!this.controle.enviando) { this.emConfirmacao = false; }
  }
}
