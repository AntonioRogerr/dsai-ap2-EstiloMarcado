import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CartaoDoImpacto, ImpactoDaProposta, ResultadoDaSimulacao, cartoesDoImpacto, diasComAtendimentos,
  diferencaComSinal, explicacaoDoResultado, mensagemDaApi, pedidoDeSimulacao, periodoPadraoDoImpacto, pontos,
  pontosDoImpactoPorDia, rotuloDaLinha } from './fidelidade-apresentacao';
import { GraficoBarrasComponent } from './grafico-barras.component';
import { OpcaoDoCatalogo, PropostaDeRegra } from './fidelidade-regras';
import { FidelidadeRegrasApi, VariacaoParaBonus } from './fidelidade-regras.service';
import { erroDoPeriodoDoImpacto } from './fidelidade-validacao';

/**
 * Simulação de um atendimento e impacto da proposta do formulário nos
 * atendimentos realizados de um período. Nada é gravado.
 */
@Component({
  selector: 'app-fidelidade-simulador', standalone: true, imports: [FormsModule, GraficoBarrasComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .tabela-impacto { overflow-x: auto; }
    .tabela-impacto table { width: 100%; border-collapse: collapse; font-size: .95rem; }
    .tabela-impacto th, .tabela-impacto td { padding: .5rem .6rem; text-align: right; border-bottom: 1px solid var(--soft); }
    .tabela-impacto th:first-child, .tabela-impacto td:first-child { text-align: left; }
    .linhas-calculo { list-style: none; padding: 0; display: grid; gap: .3rem; }
    .linhas-calculo li { display: flex; justify-content: space-between; gap: 1rem; }
  `],
  template: `<section class="surface-panel" aria-labelledby="titulo-simulacao">
      <h2 id="titulo-simulacao">Simular um atendimento</h2>
      <form class="form-grid" (ngSubmit)="simular()">
        <label>Serviço <select name="servico" [(ngModel)]="servicoId" (ngModelChange)="trocarServico()">
          <option [ngValue]="null">Escolha…</option>
          @for (s of servicos(); track s.id) { <option [ngValue]="s.id">{{ s.nome }}</option> }
        </select></label>
        <label>Variação <select name="variacao" [(ngModel)]="variacaoId" [disabled]="!servicoId">
          <option [ngValue]="null">Sem variação</option>
          @for (v of variacoes(); track v.id) { <option [ngValue]="v.id">{{ v.nome }}</option> }
        </select></label>
        <label>Preço (R$) <input type="number" name="preco" min="0" step="0.01" [(ngModel)]="preco"></label>
        <label>Data e hora <input type="datetime-local" name="quando" [(ngModel)]="quando"></label>
        <label>Calcular por <select name="base" [(ngModel)]="usarProposta">
          <option [ngValue]="false">Regra em vigor na data</option>
          <option [ngValue]="true" [disabled]="!proposta()">Nova versão do formulário</option>
        </select></label>
        <div class="form-actions"><button class="button primary" type="submit">Simular</button></div>
      </form>
      @if (erroSimulacao()) { <p class="notice error" role="alert">{{ erroSimulacao() }}</p> }
      @if (simulacao(); as r) {
        <p><strong>{{ pontos(r.total) }}</strong>
          {{ r.proposta ? 'pela nova versão' : r.versao ? 'pela versão ' + r.versao : '' }}</p>
        @if (explicacao(r)) { <p class="muted-copy">{{ explicacao(r) }}</p> }
        <ul class="linhas-calculo">
          @for (l of r.linhas; track l.tipo) { <li><span>{{ rotulo(l) }}</span><span>+{{ pontos(l.pontos) }}</span></li> }
        </ul>
      }
    </section>

    <section class="surface-panel" aria-labelledby="titulo-impacto">
      <h2 id="titulo-impacto">Impacto da nova versão</h2>
      <p class="muted-copy">Recalcula com a nova versão do formulário os atendimentos realizados do período e compara
        com os pontos que eles valem hoje.</p>
      <form class="form-grid" (ngSubmit)="calcularImpacto()">
        <label>De <input type="date" name="de" [(ngModel)]="de"></label>
        <label>Até <input type="date" name="ate" [(ngModel)]="ate"></label>
        <div class="form-actions"><button class="button primary" type="submit" [disabled]="!proposta()">
          Calcular impacto</button></div>
      </form>
      @if (!proposta()) { <p class="field-help">Preencha uma nova versão válida para calcular o impacto.</p> }
      @if (erroImpacto()) { <p class="notice error" role="alert">{{ erroImpacto() }}</p> }
      @if (impacto(); as i) {
        <div class="overview-grid">
          @for (c of cartoes(); track c.rotulo) {
            <p>{{ c.rotulo }}: <strong>{{ c.valor }}</strong> <span class="status">{{ c.detalhe }}</span></p>
          }
        </div>
        @for (grupo of [{ titulo: 'Por filial', linhas: i.porFilial }, { titulo: 'Por serviço', linhas: i.porServico }];
            track grupo.titulo) {
          @if (grupo.linhas.length) {
            <div class="tabela-impacto"><table>
              <caption class="status">{{ grupo.titulo }}</caption>
              <thead><tr><th scope="col">Nome</th><th scope="col">Atendimentos</th><th scope="col">Hoje</th>
                <th scope="col">Proposta</th><th scope="col">Diferença</th></tr></thead>
              <tbody>
                @for (l of grupo.linhas; track l.nome) {
                  <tr><td>{{ l.nome }}</td><td>{{ l.numeros.atendimentos }}</td><td>{{ l.numeros.atual }}</td>
                    <td>{{ l.numeros.proposta }}</td><td>{{ diferenca(l.numeros.diferenca) }}</td></tr>
                }
              </tbody>
            </table></div>
          }
        }
        @if (i.total.atendimentos > 0) {
          <app-grafico-barras titulo="Atendimentos que pontuam com a proposta, por dia" [pontos]="pontosPorDia(i)" />
          <div class="tabela-impacto"><table>
            <caption class="status">Por dia</caption>
            <thead><tr><th scope="col">Dia</th><th scope="col">Atendimentos</th><th scope="col">Hoje</th>
              <th scope="col">Proposta</th><th scope="col">Diferença</th></tr></thead>
            <tbody>
              @for (d of dias(i); track d.data) {
                <tr><td>{{ d.data }}</td><td>{{ d.numeros.atendimentos }}</td><td>{{ d.numeros.atual }}</td>
                  <td>{{ d.numeros.proposta }}</td><td>{{ diferenca(d.numeros.diferenca) }}</td></tr>
              }
            </tbody>
          </table></div>
        }
      }
    </section>`
})
export class FidelidadeSimuladorComponent {
  private readonly api = inject(FidelidadeRegrasApi);

  readonly estabelecimentoId = input.required<number>();
  readonly servicos = input<OpcaoDoCatalogo[]>([]);
  /** Proposta válida do formulário, ou null enquanto ele tiver erros. */
  readonly proposta = input<PropostaDeRegra | null>(null);

  servicoId: number | null = null;
  variacaoId: number | null = null;
  preco: number | null = null;
  quando = '';
  usarProposta = false;
  de = periodoPadraoDoImpacto(new Date()).de;
  ate = periodoPadraoDoImpacto(new Date()).ate;

  readonly variacoes = signal<VariacaoParaBonus[]>([]);
  readonly simulacao = signal<ResultadoDaSimulacao | null>(null);
  readonly erroSimulacao = signal<string | null>(null);
  readonly impacto = signal<ImpactoDaProposta | null>(null);
  readonly cartoes = signal<CartaoDoImpacto[]>([]);
  readonly erroImpacto = signal<string | null>(null);

  readonly pontos = pontos;
  readonly rotulo = rotuloDaLinha;
  readonly explicacao = explicacaoDoResultado;
  readonly diferenca = diferencaComSinal;
  readonly pontosPorDia = pontosDoImpactoPorDia;
  readonly dias = diasComAtendimentos;

  trocarServico(): void {
    this.variacaoId = null;
    this.variacoes.set([]);
    if (this.servicoId) {
      this.api.variacoes(this.servicoId).subscribe({ next: lista => this.variacoes.set(lista) });
    }
  }

  simular(): void {
    const pedido = pedidoDeSimulacao({ servicoId: this.servicoId, variacaoId: this.variacaoId, preco: this.preco,
      quando: this.quando, usarProposta: this.usarProposta }, this.proposta());
    this.erroSimulacao.set(pedido ? null : 'Escolha o serviço e informe um preço.');
    if (!pedido) { return; }
    this.api.simular(this.estabelecimentoId(), pedido).subscribe({
      next: resultado => this.simulacao.set(resultado),
      error: erro => { this.simulacao.set(null); this.erroSimulacao.set(mensagemDaApi(erro, 'Não foi possível simular.')); }
    });
  }

  calcularImpacto(): void {
    const proposta = this.proposta();
    this.erroImpacto.set(erroDoPeriodoDoImpacto(this.de, this.ate));
    if (!proposta || this.erroImpacto()) { return; }
    this.api.impacto(this.estabelecimentoId(), this.de, this.ate, proposta).subscribe({
      next: resultado => { this.impacto.set(resultado); this.cartoes.set(cartoesDoImpacto(resultado.total)); },
      error: erro => {
        this.impacto.set(null);
        this.erroImpacto.set(mensagemDaApi(erro, 'Não foi possível calcular o impacto.'));
      }
    });
  }
}

