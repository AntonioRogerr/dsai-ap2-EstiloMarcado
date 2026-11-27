import { aplicarDesconto, Preco, TAXA_PADRAO } from './preco-base';

export function precoFinal(valor: number, percentualDesconto: number): Preco {
  const comDesconto = aplicarDesconto({ valor, moeda: 'BRL' }, percentualDesconto);
  return { ...comDesconto, valor: comDesconto.valor + TAXA_PADRAO };
}
