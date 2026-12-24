import type { ChristmasAnimation } from '../api/types'

interface AnimationInfo {
  label: string
  description: string
  /** below this, the hub refuses the animation : the pattern wouldn't be visible */
  minLamps: number
}

export const ANIMATIONS: Record<ChristmasAnimation, AnimationInfo> = {
  SURPRISE: { label: 'Surprise', description: 'Au hasard, tantôt vite, tantôt lentement', minLamps: 1 },
  TWINKLE: { label: 'Scintillement', description: 'Deux éclats, puis une pause', minLamps: 1 },
  WINK: { label: "Clin d'œil", description: 'Un seul éclat, de temps en temps', minLamps: 1 },
  BELLS: { label: 'Cloches', description: 'Ding, dong : un éclat long, un court', minLamps: 1 },
  GARLAND: { label: 'Guirlande', description: 'Une lampe sur deux, en alternance', minLamps: 2 },
  WAVE: { label: 'Vague', description: "Les lampes changent l'une après l'autre", minLamps: 2 },
  STARS: { label: 'Étoiles', description: 'Une lampe à la fois, dans le désordre', minLamps: 2 },
  TREE: { label: 'Sapin', description: "De la première à la dernière, puis l'inverse", minLamps: 2 },
}

/** December, and until Epiphany. */
export function isChristmasTime(date = new Date()) {
  return date.getMonth() === 11 || (date.getMonth() === 0 && date.getDate() <= 6)
}
