import { describe, expect, it } from 'vitest'
import { findingCategoryLabel } from './utils'

describe('findingCategoryLabel', () => {
  it('turns internal rubric codes into reader-facing labels', () => {
    expect(findingCategoryLabel('A')).toBe('보도 태도가 드러나는 표현')
    expect(findingCategoryLabel('E')).toBe('평가·감정이 담긴 표현')
    expect(findingCategoryLabel('G')).toBe('확신·범주화가 드러나는 표현')
  })

  it('does not leak an unknown internal code', () => {
    expect(findingCategoryLabel('A1')).toBe('표현 차이')
  })
})
