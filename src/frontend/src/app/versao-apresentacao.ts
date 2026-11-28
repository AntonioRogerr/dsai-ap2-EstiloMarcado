import { formatarDataHora } from './data-apresentacao';

/** Resposta de `GET /api/versao`. */
export interface VersaoAplicacao {
  commit: string;
  dataBuild: string | null;
  versaoSchema: string | null;
}

const SHA_GIT = /^[0-9a-f]{7,40}$/i;

/** Sete primeiros caracteres do SHA, ou `null` quando o commit não é um SHA do Git. */
export function shaCurto(commit: string | null | undefined): string | null {
  const valor = commit?.trim() ?? '';
  return SHA_GIT.test(valor) ? valor.slice(0, 7) : null;
}

/** Texto curto do rodapé. */
export function textoVersao(versao: VersaoAplicacao | null): string {
  const sha = shaCurto(versao?.commit);
  return sha ? `versão ${sha}` : 'versão desconhecida';
}

/** Detalhes no `title` do rodapé: SHA completo, data do build (UTC) e schema. */
export function detalheVersao(versao: VersaoAplicacao | null): string {
  if (!versao) { return 'Versão indisponível'; }
  const commit = shaCurto(versao.commit) ? versao.commit.trim() : 'desconhecido';
  const partes = [`Commit ${commit}`];
  if (versao.dataBuild) { partes.push(`build ${formatarDataHora(versao.dataBuild)} UTC`); }
  if (versao.versaoSchema) { partes.push(`schema V${versao.versaoSchema}`); }
  return partes.join(' · ');
}
