/** Capa de uma variação, como a API do catálogo devolve. */
export interface CapaDaVariacao {
  fotoId: number;
  url: string;
  urlMiniatura: string;
  textoAlternativo: string;
}

/**
 * O que um `<img>` precisa para mostrar a variação: `src` é a miniatura, leve
 * para a listagem, e `srcAmpliada` é a foto original, para quando o cliente
 * abrir a imagem.
 */
export interface ImagemApresentada {
  src: string;
  srcAmpliada: string;
  alt: string;
  temFoto: boolean;
}

/** Imagem usada quando a variação ainda não tem foto. */
export const IMAGEM_SEM_FOTO = '/opcao-sem-foto.svg';

/** Únicos formatos de URL de foto que a API gera: mesma origem e sem extensão. */
const URL_DE_FOTO = /^\/api\/fotos\/\d+\/conteudo$/;
const URL_DE_MINIATURA = /^\/api\/fotos\/\d+\/miniatura$/;

/**
 * Imagem de capa de uma variação. Sem capa, ou com uma URL fora do formato
 * da API (outro domínio, `javascript:`), mostra a imagem substituta com um
 * texto alternativo que cita a variação.
 */
export function imagemDaVariacao(nomeDaVariacao: string, capa: CapaDaVariacao | null | undefined): ImagemApresentada {
  const nome = nomeDaVariacao.trim() || 'opção de corte';
  const texto = capa?.textoAlternativo?.trim() ?? '';
  if (capa && URL_DE_FOTO.test(capa.url) && texto.length > 0) {
    const miniatura = URL_DE_MINIATURA.test(capa.urlMiniatura ?? '') ? capa.urlMiniatura : capa.url;
    return { src: miniatura, srcAmpliada: capa.url, alt: texto, temFoto: true };
  }
  return { src: IMAGEM_SEM_FOTO, srcAmpliada: IMAGEM_SEM_FOTO, alt: `Sem foto de ${nome}`, temFoto: false };
}

/** Recomendações da variação, já com o rótulo de cada uma; textos vazios ficam de fora. */
export function recomendacoesDaVariacao(variacao: { indicadoPara?: string | null; manutencao?: string | null }): string[] {
  const linhas: string[] = [];
  const indicado = variacao.indicadoPara?.trim();
  const manutencao = variacao.manutencao?.trim();
  if (indicado) {
    linhas.push(`Indicado para: ${indicado}`);
  }
  if (manutencao) {
    linhas.push(`Manutenção: ${manutencao}`);
  }
  return linhas;
}
