import { CcDtScNodeInfo } from './core-component-node';

type Card = { min: number; max: number };

function dtSc(based?: Card, prev?: Card): CcDtScNodeInfo {
  return new CcDtScNodeInfo({ dtScNode: {}, fireChangeEvent: () => {} } as any, {
    cardinality: { min: 0, max: 1 },
    based: based ? { cardinality: based } : undefined,
    prevCardinality: prev,
    dtScAwdPriList: []
  } as any);
}

function prohibitedDisabled(info: CcDtScNodeInfo): boolean {
  return info.allowedCardinalities.find(e => e.value === 'Prohibited').disabled;
}

describe('CcDtScNodeInfo cardinality options', () => {
  it('disables Prohibited for an SC without a base or a previous revision', () => {
    const info = dtSc();
    expect(prohibitedDisabled(info)).toBe(true);
    expect(info.isCardinalityEditable).toBe(true);
  });

  it('allows Prohibited over an optional base SC', () => {
    const info = dtSc({ min: 0, max: 1 });
    expect(prohibitedDisabled(info)).toBe(false);
    expect(info.isCardinalityEditable).toBe(true);
  });

  it('allows Prohibited again after an optional or prohibited previous revision without a base', () => {
    for (const prev of [{ min: 0, max: 1 }, { min: 0, max: 0 }]) {
      const info = dtSc(undefined, prev);
      expect(prohibitedDisabled(info)).toBe(false);
      expect(info.isCardinalityEditable).toBe(true);
    }
  });

  it('keeps a required base SC non-editable', () => {
    expect(dtSc({ min: 1, max: 1 }).isCardinalityEditable).toBe(false);
  });
});
