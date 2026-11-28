import { ChangeDetectionStrategy, Component, Injectable, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { VersaoAplicacao, detalheVersao, textoVersao } from './versao-apresentacao';

/** Consulta a versão publicada uma única vez por carregamento da página. */
@Injectable({ providedIn: 'root' })
export class VersaoService {
  private readonly http = inject(HttpClient);
  private consultada = false;
  readonly versao = signal<VersaoAplicacao | null>(null);

  carregar(): void {
    if (this.consultada) { return; }
    this.consultada = true;
    // Sem versão, o rodapé mostra "versão desconhecida"; a página segue normal.
    this.http.get<VersaoAplicacao>('/api/versao').subscribe({
      next: versao => this.versao.set(versao),
      error: () => this.versao.set(null)
    });
  }
}

@Component({
  selector: 'app-versao-rodape',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="versao-rodape" [attr.title]="detalhe()">{{ texto() }}</span>`
})
export class VersaoRodapeComponent {
  private readonly servico = inject(VersaoService);
  readonly texto = computed(() => textoVersao(this.servico.versao()));
  readonly detalhe = computed(() => detalheVersao(this.servico.versao()));

  constructor() { this.servico.carregar(); }
}
