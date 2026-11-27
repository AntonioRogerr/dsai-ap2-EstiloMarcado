export interface Preco {
  valor: number;
  moeda: 'BRL';
}

export const TAXA_PADRAO = 0.1;

export function aplicarDesconto(preco: Preco, percentual: number): Preco {
  const fator = 1 - percentual / 100;
  return { valor: Math.round(preco.valor * fator * 100) / 100, moeda: preco.moeda };
}
