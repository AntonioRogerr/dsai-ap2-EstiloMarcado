import { Component, effect, inject, input, output, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Observable, map } from 'rxjs';
import { AcoesComparecimentoComponent } from './acoes-comparecimento.component';
import { Agendamento, AgendamentoApi, PendentesAtrasados, PendentesDoDia } from './agendamento.service';
import { AuthService } from './auth.service';
import { LIMITE_TEXTO, ehResultado, mensagemSucesso } from './comparecimento-acoes';
import { Desfecho } from './comparecimento-controle';
import { EstadoListaComponent } from './estado-lista.component';
import { classificarLista, orientacaoVazia } from './estados-interface';
import { ControleLote, SelecaoPendentes, agruparPorProfissional, avisoAtrasados, diaInicial, opcoesDeDia, resumoPendentes }
  from './pendentes-registro';
import { UiIconComponent } from './ui-icon.component';

/**
 * Atendimentos do dia anterior sem registro de comparecimento. O profissional
 * registra um a um; a recepção e o administrador também podem selecionar
 * vários e registrar em lote.
 */
@Component({
  selector: 'app-pendentes-registro',
  standalone: true,
  imports: [FormsModule, AcoesComparecimentoComponent, EstadoListaComponent, UiIconComponent],
  styles: [`
    .pendentes-grupo { display: grid; gap: .5rem; margin-top: 1rem; }
    .pendentes-grupo h3 { margin: 0; font-size: 1rem; }
    .pendente-item { display: grid; grid-template-columns: auto 1fr; gap: .75rem; align-items: start; }
    .pendente-item.sem-selecao { grid-template-columns: 1fr; }
    .pendente-item app-acoes-comparecimento { grid-column: 1 / -1; }
    .lote-barra { display: grid; gap: .6rem; padding: .75rem; border-radius: .6rem; background: var(--soft); }
    .lote-barra label { display: flex; gap: .5rem; align-items: center; }
    .dias-pendentes { display: flex; flex-wrap: wrap; gap: .4rem; margin: .5rem 0; }
  `],
  template: `
    <section class="surface-panel section-card" aria-labelledby="pendentes-titulo">
      <div class="section-title"><div><p class="eyebrow">Comparecimento</p>
        <h2 id="pendentes-titulo">Pendentes de registro</h2></div><app-icon name="clock" /></div>
      @if (aviso()) { <p class="notice success" role="status">{{ aviso() }}</p> }
      @if (atrasados(); as contagem) {
        @if (avisoAtrasados(contagem); as atraso) { <p class="notice" role="status">{{ atraso }}</p> }
        @if (opcoesDeDia(contagem).length > 1) {
          <div class="dias-pendentes" role="group" aria-label="Dia dos pendentes">
            @for (opcao of opcoesDeDia(contagem); track opcao.data) {
              <button type="button" class="button small" [class.primary]="opcao.data === diaEscolhido()"
                [class.ghost]="opcao.data !== diaEscolhido()" [attr.aria-pressed]="opcao.data === diaEscolhido()"
                [disabled]="lote.enviando" (click)="escolherDia(opcao.data)">{{ opcao.rotulo }}</button>
            }
          </div>
        }
      }
      @switch (estado()) {
        @case ('carregando') { <app-estado-lista [estado]="'carregando'" [titulo]="'Carregando pendentes…'" /> }
        @case ('erro') {
          <app-estado-lista [estado]="'erro'" [titulo]="'Não foi possível carregar os pendentes'"
            [descricao]="erro()" [icone]="'clock'">
            <button class="button primary" type="button" (click)="carregar()">Tentar novamente</button>
          </app-estado-lista>
        }
        @case ('sem-dados') {
          <app-estado-lista [estado]="'sem-dados'" [titulo]="vazio.titulo" [descricao]="vazio.descricao"
            [icone]="'check'" />
        }
        @case ('sem-resultado') {
          <app-estado-lista [estado]="'sem-resultado'" [titulo]="'Nenhum pendente deste profissional'"
            [descricao]="'Os atendimentos de ontem deste profissional já têm registro.'" [icone]="'check'" />
        }
        @default {
          <p class="muted-copy">{{ resumo() }}</p>
          @if (modo() === 'filial') {
            <div class="lote-barra" role="group" aria-label="Registro em lote">
              <label><input type="checkbox" [checked]="selecao.todosMarcados(itens())"
                [disabled]="lote.enviando" (change)="selecao.alternarTodos(itens())"> Selecionar todos</label>
              <label>Observação do lote (opcional)
                <input [(ngModel)]="lote.observacao" [maxlength]="limite" [disabled]="lote.enviando"></label>
              @if (lote.confirmandoFalta) {
                <p><strong>Registrar falta para {{ selecao.total }} atendimento(s)?</strong></p>
              }
              <div class="form-actions">
                @if (lote.confirmandoFalta) {
                  <button class="button primary" type="button" [disabled]="lote.enviando"
                    (click)="registrarLote('NAO_COMPARECEU')">Confirmar faltas</button>
                  <button class="button ghost" type="button" [disabled]="lote.enviando"
                    (click)="lote.cancelarFalta()">Voltar</button>
                } @else {
                  <button class="button primary" type="button" [disabled]="lote.enviando || !selecao.total"
                    (click)="registrarLote('REALIZADO')">
                    {{ lote.enviando ? 'Registrando…' : 'Compareceram (' + selecao.total + ')' }}</button>
                  <button class="button ghost" type="button" [disabled]="lote.enviando || !selecao.total"
                    (click)="registrarLote('NAO_COMPARECEU')">Faltaram ({{ selecao.total }})</button>
                }
              </div>
              @if (lote.erro) { <p class="notice error" role="alert">{{ lote.erro }}</p> }
              @if (lote.sucesso) { <p class="notice success" role="status">{{ lote.sucesso }}</p> }
            </div>
          }
          @for (grupo of grupos(); track grupo.profissionalId) {
            <div class="pendentes-grupo">
              <h3>{{ grupo.profissionalNome }}</h3>
              <div class="user-list">
                @for (item of grupo.itens; track item.id) {
                  <article class="pendente-item" [class.sem-selecao]="modo() !== 'filial'">
                    @if (modo() === 'filial') {
                      <input type="checkbox" [checked]="selecao.contem(item.id)" [disabled]="lote.enviando"
                        (change)="selecao.alternar(item.id)" [attr.aria-label]="'Selecionar atendimento #' + item.id">
                    }
                    <div><strong>{{ item.inicio.slice(11, 16) }} · {{ item.servicoNome }}</strong>
                      <small>{{ item.clienteId ? 'Cliente #' + item.clienteId : 'Atendimento #' + item.id }}</small></div>
                    <app-acoes-comparecimento [item]="item" [fuso]="fuso()" (concluido)="aoRegistrarUm($event)" />
                  </article>
                }
              </div>
            </div>
          }
        }
      }
    </section>
  `
})
export class PendentesRegistroComponent {
  private readonly api = inject(AgendamentoApi);
  /** `profissional` usa a própria agenda; `filial` usa a filial e libera o lote. */
  readonly modo = input<'profissional' | 'filial'>('profissional');
  readonly unidadeId = input<number | null>(null);
  readonly profissionalId = input<number | null>(null);
  /** Mude o valor para pedir uma nova consulta (por exemplo, depois de registrar na agenda). */
  readonly versao = input(0);
  /** Algo foi registrado aqui: a agenda ao lado deve se atualizar. */
  readonly alterado = output<void>();

  readonly dados = signal<PendentesDoDia | null>(null);
  readonly carregando = signal(false);
  readonly erro = signal('');
  readonly aviso = signal('');
  readonly atrasados = signal<PendentesAtrasados | null>(null);
  readonly diaEscolhido = signal<string | null>(null);
  readonly opcoesDeDia = opcoesDeDia;
  readonly avisoAtrasados = avisoAtrasados;
  readonly selecao = new SelecaoPendentes();
  readonly lote = new ControleLote<Agendamento>(this.api, () => { this.carregar(); this.alterado.emit(); });
  readonly vazio = orientacaoVazia('pendentes-registro');
  readonly limite = LIMITE_TEXTO;

  constructor() {
    effect(() => {
      this.modo(); this.unidadeId(); this.profissionalId(); this.versao();
      untracked(() => this.carregar());
    });
  }

  itens(): Agendamento[] { return this.dados()?.itens ?? []; }
  grupos() { return agruparPorProfissional(this.itens()); }
  fuso(): string { return this.dados()?.fusoHorario ?? 'America/Sao_Paulo'; }
  resumo(): string { return resumoPendentes(this.itens().length, this.dados()?.data ?? ''); }

  estado() {
    return classificarLista({ carregando: this.carregando() && !this.dados(), erro: !!this.erro(),
      total: this.itens().length, filtrosAtivos: this.modo() === 'filial' && this.profissionalId() !== null ? 1 : 0 });
  }

  /** Consulta a contagem dos dias atrasados e, em seguida, os pendentes do dia aberto. */
  carregar(): void {
    const unidade = this.unidadeId();
    const filial = this.modo() === 'filial';
    if (filial && !unidade) { return; }
    const contagem = filial ? this.api.pendentesAtrasadosDaFilial(unidade!, this.profissionalId())
      : this.api.pendentesAtrasadosDoProfissional();
    this.carregando.set(true);
    this.erro.set('');
    contagem.subscribe({
      next: atrasados => {
        this.atrasados.set(atrasados);
        this.carregarDia(diaInicial(atrasados, this.diaEscolhido()));
      },
      error: e => this.falhar(e)
    });
  }

  escolherDia(data: string): void {
    if (data === this.diaEscolhido() || this.lote.enviando) { return; }
    this.aviso.set('');
    this.carregarDia(data);
  }

  /** Ontem vem da consulta do dia anterior; um dia atrasado, da consulta por período. */
  private carregarDia(data: string): void {
    const atrasados = this.atrasados();
    const unidade = this.unidadeId();
    if (!atrasados) { return; }
    const filial = this.modo() === 'filial';
    this.diaEscolhido.set(data);
    const consulta: Observable<PendentesDoDia> = data === atrasados.ate
      ? (filial ? this.api.pendentesDoDiaAnteriorDaFilial(unidade!, this.profissionalId())
        : this.api.pendentesDoDiaAnteriorDoProfissional())
      : (filial ? this.api.pendentesDaFilial(unidade!, data, data, this.profissionalId())
        : this.api.pendentesDoProfissional(data, data))
        .pipe(map(itens => ({ data, fusoHorario: atrasados.fusoHorario, itens })));
    this.carregando.set(true);
    consulta.subscribe({
      next: resposta => {
        this.dados.set(resposta);
        this.selecao.manterSo(resposta.itens);
        this.carregando.set(false);
      },
      error: e => this.falhar(e)
    });
  }

  private falhar(erro: unknown): void {
    this.dados.set(null);
    this.erro.set(AuthService.mensagemErro(erro));
    this.carregando.set(false);
  }

  registrarLote(resultado: 'REALIZADO' | 'NAO_COMPARECEU'): void {
    const unidade = this.unidadeId();
    if (!unidade) { return; }
    this.aviso.set('');
    this.lote.registrar(unidade, this.selecao.selecionados(this.itens()), resultado);
  }

  /** Um item registrado individualmente sai da lista na próxima consulta. */
  aoRegistrarUm(desfecho: Desfecho<Agendamento>): void {
    const atualizado = desfecho.atualizado;
    this.aviso.set(atualizado && ehResultado(atualizado.status) ? mensagemSucesso(atualizado.status, false) : '');
    if (atualizado || desfecho.recarregar) {
      this.carregar();
      this.alterado.emit();
    }
  }
}
