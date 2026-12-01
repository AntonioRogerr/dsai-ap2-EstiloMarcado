import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { forkJoin, of, switchMap } from 'rxjs';
import { EstadoListaComponent } from './estado-lista.component';
import { EstabelecimentoService } from './estabelecimento.service';
import { emVigorEProxima, linhasDaComparacao, mensagemDaApi, parPadraoDeComparacao, periodoDeVigencia, resumoDaRegra,
  rotuloDaSituacao, textoDoBonus, instanteNaHoraLocal } from './fidelidade-apresentacao';
import { FidelidadeFormularioComponent } from './fidelidade-formulario.component';
import { FormularioDeRegra, OpcaoDoCatalogo, VersaoDeRegra, formularioDaVersao, formularioVazio, opcoesPorFilial,
  propostaDoFormulario } from './fidelidade-regras';
import { FidelidadeRegrasApi } from './fidelidade-regras.service';
import { FidelidadeSimuladorComponent } from './fidelidade-simulador.component';
import { FidelidadeCarteirasComponent } from './fidelidade-carteiras.component';
import { FidelidadePainelComponent } from './fidelidade-painel.component';
import { FidelidadeValidadeComponent } from './fidelidade-validade.component';
import { FidelidadeVencimentosComponent } from './fidelidade-vencimentos.component';
import { errosDoFormulario } from './fidelidade-validacao';

/** Regras do programa de fidelidade do estabelecimento (`/administracao/fidelidade`). */
@Component({
  selector: 'app-fidelidade-regras', standalone: true,
  imports: [EstadoListaComponent, FidelidadeFormularioComponent, FidelidadeSimuladorComponent,
    FidelidadeValidadeComponent, FidelidadeCarteirasComponent, FidelidadePainelComponent,
    FidelidadeVencimentosComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .versoes { display: grid; gap: .9rem; list-style: none; padding: 0; }
    .versoes > li { border: 1px solid var(--line); border-radius: 14px; padding: .9rem 1rem; }
    .versao-topo { display: flex; align-items: center; justify-content: space-between; gap: .75rem; flex-wrap: wrap; }
    .badge-vigente { background: #d9ecdf; color: #295f42; }
    .badge-programada { background: #f0dcae; }
    .badge-encerrada { background: var(--soft); color: var(--muted); }
    .badge-cancelada { background: #f4e4e4; color: #8f2435; }
  `],
  template: `<div class="page-stack">
    <header class="page-heading"><p class="eyebrow">Fidelidade</p><h1>Regras de pontos</h1>
      <p>Quantos pontos cada atendimento realizado vale. Cada versão vale a partir do seu início, e mudar a regra
        não muda os pontos de atendimentos que já aconteceram.</p></header>

    @if (estado() !== 'conteudo') {
      <app-estado-lista [estado]="estado()" icone="sparkles"
        [titulo]="estado() === 'carregando' ? 'Carregando as regras…' : 'Não foi possível carregar as regras'"
        [descricao]="erro()">
        @if (estado() === 'erro') { <button class="button primary" type="button" (click)="carregar()">Tentar novamente</button> }
      </app-estado-lista>
    } @else {
      <section class="surface-panel" aria-labelledby="titulo-vigor">
        <h2 id="titulo-vigor">Em vigor</h2>
        @if (emVigor().vigente; as v) {
          <p><strong>{{ resumo(v) }}</strong></p>
          <p class="muted-copy">{{ periodo(v) }} · versão {{ v.numero }}</p>
        } @else {
          <p class="muted-copy">O programa ainda não foi configurado: nenhum atendimento ganha pontos.</p>
        }
        @if (emVigor().proxima; as p) {
          <p class="notice">Próxima troca em {{ instante(p.vigenteDesde) }}: {{ resumo(p) }}</p>
        }
      </section>

      <section class="surface-panel" aria-labelledby="titulo-nova">
        <h2 id="titulo-nova">Nova versão</h2>
        @if (gestor()) {
          @if (emVigor().vigente; as v) {
            <button class="button ghost" type="button" (click)="partirDe(v)">Partir da regra em vigor</button>
          }
          @if (sucesso()) { <p class="notice" role="status">{{ sucesso() }}</p> }
          <app-fidelidade-formulario [formulario]="formulario()" [servicos]="servicos()" [categorias]="categorias()"
            [revisao]="revisao()"
            [enviando]="publicando()" [erroDaApi]="erroPublicacao()" (alterado)="alterou()" (enviar)="publicar()" />
        } @else {
          <p class="muted-copy">Só o administrador da filial principal altera o programa. Você pode consultar as
            versões e simular.</p>
        }
      </section>

      <app-fidelidade-simulador [estabelecimentoId]="estabelecimentoId()!" [servicos]="servicos()"
        [proposta]="proposta()" />

      <app-fidelidade-painel [estabelecimentoId]="estabelecimentoId()!" />
      <app-fidelidade-validade [estabelecimentoId]="estabelecimentoId()!" [gestor]="gestor()" />
      <app-fidelidade-vencimentos [estabelecimentoId]="estabelecimentoId()!" />
      <app-fidelidade-carteiras [estabelecimentoId]="estabelecimentoId()!" [gestor]="gestor()" />

      <section class="surface-panel" aria-labelledby="titulo-historico">
        <h2 id="titulo-historico">Histórico de versões</h2>
        @if (erroCancelamento()) { <p class="notice error" role="alert">{{ erroCancelamento() }}</p> }
        @if (versoes().length === 0) { <p class="muted-copy">Nenhuma versão publicada.</p> }
        @if (versoes().length > 1) {
          <div class="form-grid" role="group" aria-label="Comparar versões">
            <label>Comparar a versão <select (change)="compararDe.set(+$any($event.target).value)">
              @for (v of versoes(); track v.numero) {
                <option [value]="v.numero" [selected]="v.numero === compararDe()">{{ v.numero }}</option>
              }
            </select></label>
            <label>com a versão <select (change)="compararPara.set(+$any($event.target).value)">
              @for (v of versoes(); track v.numero) {
                <option [value]="v.numero" [selected]="v.numero === compararPara()">{{ v.numero }}</option>
              }
            </select></label>
            <div class="form-actions"><button class="button ghost" type="button" (click)="comparar()">Comparar</button></div>
          </div>
          @if (comparacao(); as linhas) {
            @if (linhas.length) { <ul aria-live="polite">@for (l of linhas; track $index) { <li>{{ l }}</li> }</ul> }
            @else { <p class="muted-copy" aria-live="polite">As duas versões têm a mesma regra.</p> }
          }
        }
        <ul class="versoes">
          @for (v of versoes(); track v.numero) {
            <li>
              <div class="versao-topo">
                <h3>Versão {{ v.numero }}</h3>
                <span class="badge" [class]="'badge ' + situacao(v).classe">{{ situacao(v).texto }}</span>
              </div>
              <p>{{ resumo(v) }}</p>
              <p class="status">{{ periodo(v) }}</p>
              @if (v.bonus.length) {
                <ul>@for (b of v.bonus; track $index) { <li>{{ bonus(b) }}</li> }</ul>
              }
              @if (v.motivo) { <p class="muted-copy">Motivo: {{ v.motivo }}</p> }
              <p class="status">Publicada por {{ v.criadaPor }} em {{ instante(v.criadaEm) }}
                @if (v.canceladaPor) { · cancelada por {{ v.canceladaPor }} }</p>
              @if (gestor() && v.situacao === 'PROGRAMADA') {
                @if (confirmando() === v.numero) {
                  <div class="form-actions">
                    <button class="button primary" type="button" (click)="cancelar(v.numero)">Confirmar cancelamento</button>
                    <button class="button ghost" type="button" (click)="confirmando.set(null)">Manter</button>
                  </div>
                } @else {
                  <button class="button ghost" type="button" (click)="confirmando.set(v.numero)">Cancelar versão</button>
                }
              }
            </li>
          }
        </ul>
      </section>
    }
  </div>`
})
export class FidelidadeRegrasComponent implements OnInit {
  private readonly api = inject(FidelidadeRegrasApi);
  private readonly estabelecimentos = inject(EstabelecimentoService);

  readonly estado = signal<'carregando' | 'erro' | 'conteudo'>('carregando');
  readonly erro = signal('');
  readonly estabelecimentoId = signal<number | null>(null);
  readonly gestor = signal(false);
  readonly versoes = signal<VersaoDeRegra[]>([]);
  readonly servicos = signal<OpcaoDoCatalogo[]>([]);
  readonly categorias = signal<OpcaoDoCatalogo[]>([]);
  readonly formulario = signal<FormularioDeRegra>(formularioVazio());
  readonly revisao = signal(0);
  readonly publicando = signal(false);
  readonly erroPublicacao = signal<string | null>(null);
  readonly sucesso = signal<string | null>(null);
  readonly confirmando = signal<number | null>(null);
  readonly erroCancelamento = signal<string | null>(null);
  readonly compararDe = signal<number | null>(null);
  readonly compararPara = signal<number | null>(null);
  readonly comparacao = signal<string[] | null>(null);

  readonly emVigor = computed(() => emVigorEProxima(this.versoes()));
  /** Proposta do formulário quando ele está válido; serve à simulação e ao impacto. */
  readonly proposta = computed(() => {
    this.revisao();
    const formulario = this.formulario();
    return errosDoFormulario(formulario, new Date()).length ? null : propostaDoFormulario(formulario);
  });

  readonly resumo = resumoDaRegra;
  readonly periodo = periodoDeVigencia;
  readonly situacao = (v: VersaoDeRegra) => rotuloDaSituacao(v.situacao);
  readonly bonus = textoDoBonus;
  readonly instante = instanteNaHoraLocal;

  ngOnInit(): void {
    this.carregar();
  }

  /** Filial da sessão, estabelecimento, serviços das filiais ativas e histórico. */
  carregar(): void {
    this.estado.set('carregando');
    this.estabelecimentos.minhaFilial().pipe(
      switchMap(filial => forkJoin({
        filial: of(filial),
        estabelecimento: this.estabelecimentos.estabelecimento(filial.estabelecimentoId),
        versoes: this.api.historico(filial.estabelecimentoId)
      })),
      switchMap(({ filial, estabelecimento, versoes }) => {
        const ativas = estabelecimento.filiais.filter(f => f.ativa);
        return forkJoin({
          filial: of(filial), versoes: of(versoes),
          servicos: ativas.length ? forkJoin(ativas.map(f => this.estabelecimentos.servicosDisponiveis(f.id))) : of([]),
          categorias: ativas.length ? forkJoin(ativas.map(f => this.api.categorias(f.id))) : of([]),
          ativas: of(ativas)
        });
      })
    ).subscribe({
      next: ({ filial, versoes, servicos, categorias, ativas }) => {
        this.estabelecimentoId.set(filial.estabelecimentoId);
        this.gestor.set(filial.principal && filial.ativa);
        this.definirVersoes(versoes);
        this.servicos.set(opcoesPorFilial(ativas.map((f, i) => ({ nome: f.nome, itens: servicos[i] ?? [] }))));
        this.categorias.set(opcoesPorFilial(ativas.map((f, i) => ({ nome: f.nome, itens: categorias[i] ?? [] }))));
        this.estado.set('conteudo');
      },
      error: erro => { this.erro.set(mensagemDaApi(erro, 'Tente de novo em instantes.')); this.estado.set('erro'); }
    });
  }

  alterou(): void {
    this.revisao.update(n => n + 1);
    this.sucesso.set(null);
  }

  partirDe(versao: VersaoDeRegra): void {
    this.formulario.set(formularioDaVersao(versao));
    this.alterou();
  }

  publicar(): void {
    const id = this.estabelecimentoId();
    if (!id) { return; }
    this.publicando.set(true);
    this.erroPublicacao.set(null);
    this.api.publicar(id, propostaDoFormulario(this.formulario())).subscribe({
      next: versao => {
        this.publicando.set(false);
        this.formulario.set(formularioVazio());
        this.alterou();
        this.sucesso.set(`Versão ${versao.numero} publicada.`);
        this.recarregarHistorico(id);
      },
      error: erro => {
        this.publicando.set(false);
        this.erroPublicacao.set(mensagemDaApi(erro, 'Não foi possível publicar a versão.'));
      }
    });
  }

  cancelar(numero: number): void {
    const id = this.estabelecimentoId();
    if (!id) { return; }
    this.erroCancelamento.set(null);
    this.api.cancelar(id, numero).subscribe({
      next: () => { this.confirmando.set(null); this.recarregarHistorico(id); },
      error: erro => this.erroCancelamento.set(mensagemDaApi(erro, 'Não foi possível cancelar a versão.'))
    });
  }

  comparar(): void {
    const id = this.estabelecimentoId();
    const de = this.compararDe();
    const para = this.compararPara();
    if (!id || de === null || para === null) { return; }
    this.api.comparar(id, de, para).subscribe({
      next: comparacao => this.comparacao.set(linhasDaComparacao(comparacao)),
      error: erro => this.erroCancelamento.set(mensagemDaApi(erro, 'Não foi possível comparar as versões.'))
    });
  }

  private recarregarHistorico(id: number): void {
    this.api.historico(id).subscribe({ next: versoes => this.definirVersoes(versoes) });
  }

  /** Guarda o histórico e sugere comparar a penúltima com a última versão. */
  private definirVersoes(versoes: VersaoDeRegra[]): void {
    this.versoes.set(versoes);
    const par = parPadraoDeComparacao(versoes.map(v => v.numero));
    this.compararDe.set(par?.de ?? null);
    this.compararPara.set(par?.para ?? null);
    this.comparacao.set(null);
  }
}
