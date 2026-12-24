import { Check, LoaderCircle, Play, Square } from 'lucide-react'
import { useState } from 'react'
import type { ChristmasAnimation, Module } from '../api/types'
import { useChristmas, useStartChristmas, useStopChristmas } from '../hooks/queries'
import { ANIMATIONS } from '../lib/christmas'
import { groupByRoom, isActivator, moduleName } from '../lib/modules'
import { Group, Row, RowIcon } from './ui/Group'
import { Segmented } from './ui/Segmented'
import { Sheet } from './ui/Sheet'
import { Toggle } from './ui/Toggle'

type Minutes = '5' | '10' | '20'

const isUsable = (module: Module) => module.connected && module.enabled

/** Starts and stops the Christmas animations of the hub. */
export function ChristmasSheet({ modules, onClose }: { modules: Module[]; onClose: () => void }) {
  const { data: status } = useChristmas()
  const start = useStartChristmas()
  const stop = useStopChristmas()
  // Room by room : the hub plays the patterns in this order
  const lamps = groupByRoom(modules.filter(isActivator)).flatMap(([, list]) => list)
  const usable = lamps.filter(isUsable)
  // Only the lights are chosen by default : a plain relay may drive something else
  const [selected, setSelected] = useState(
    () => new Set(usable.filter((m) => m.type === 'PULSE_RELAY_ACTIVATOR').map((m) => m.id)),
  )
  const [animation, setAnimation] = useState<ChristmasAnimation>('SURPRISE')
  const [minutes, setMinutes] = useState<Minutes>('10')

  const show = status?.show
  const chosen = usable.filter((m) => selected.has(m.id))
  const available = (Object.keys(ANIMATIONS) as ChristmasAnimation[]).filter(
    (key) => ANIMATIONS[key].minLamps <= Math.max(1, chosen.length),
  )
  const current = available.includes(animation) ? animation : available[0]

  if (show) {
    const end = new Date(show.endsAt).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })
    return (
      <Sheet open onClose={onClose} title="Noël">
        <Group footer="À la fin, chaque lampe revient à son état de départ. Cela peut prendre jusqu'à une minute.">
          <Row label="Animation" value={ANIMATIONS[show.animation].label} />
          <Row
            label="Lampes"
            value={
              show.modules.length > 2
                ? `${show.modules.length} lampes`
                : show.modules.map((id) => moduleName(modules.find((m) => m.id === id), id)).join(', ')
            }
          />
          <Row label="Fin" value={show.restoring ? 'En cours…' : `Vers ${end}`} />
        </Group>
        <Group>
          <Row
            destructive
            label={stop.isPending || show.restoring ? 'Arrêt en cours…' : 'Arrêter'}
            icon={
              <RowIcon className="bg-ios-red">
                <Square className="size-4" fill="currentColor" />
              </RowIcon>
            }
            onClick={stop.isPending || show.restoring ? undefined : () => stop.mutate()}
          />
        </Group>
      </Sheet>
    )
  }

  return (
    <Sheet open onClose={onClose} title="Noël">
      {usable.length > 1 && (
        <Group>
          <Row
            label={chosen.length === usable.length ? 'Tout désélectionner' : 'Tout sélectionner'}
            value={`${chosen.length} sur ${usable.length}`}
            onClick={() => setSelected(new Set(chosen.length === usable.length ? [] : usable.map((m) => m.id)))}
          />
        </Group>
      )}
      {groupByRoom(lamps).map(([room, list], _index, all) => (
        <Group key={room} title={all.length > 1 ? room : 'Lampes'}>
          {list.map((module) => (
            <Row key={module.id} label={moduleName(module)} value={isUsable(module) ? undefined : 'Indisponible'}>
              <Toggle
                label={`Animer ${moduleName(module)}`}
                checked={isUsable(module) && selected.has(module.id)}
                disabled={!isUsable(module)}
                onChange={(checked) =>
                  setSelected((previous) => {
                    const next = new Set(previous)
                    if (checked) next.add(module.id)
                    else next.delete(module.id)
                    return next
                  })
                }
              />
            </Row>
          ))}
        </Group>
      ))}
      <Group
        title="Animation"
        footer={chosen.length < 2 ? "D'autres animations apparaissent à partir de deux lampes." : undefined}
      >
        {available.map((key) => (
          <button
            key={key}
            type="button"
            aria-pressed={key === current}
            onClick={() => setAnimation(key)}
            className="flex min-h-11 w-full items-center gap-3 px-4 py-2 text-left transition active:bg-neutral-100 dark:active:bg-neutral-700"
          >
            <span className="min-w-0 flex-1">
              <span className="block text-[17px]">{ANIMATIONS[key].label}</span>
              <span className="block text-[13px] text-neutral-500 dark:text-neutral-400">{ANIMATIONS[key].description}</span>
            </span>
            {key === current && <Check className="size-5 shrink-0 text-ios-blue" strokeWidth={2.5} />}
          </button>
        ))}
      </Group>
      <div className="mb-6">
        <Segmented<Minutes>
          label="Durée"
          value={minutes}
          onChange={setMinutes}
          options={[
            { value: '5', label: '5 min' },
            { value: '10', label: '10 min' },
            { value: '20', label: '20 min' },
          ]}
        />
      </div>
      <Group footer="Le nombre de changements par minute est limité pour ménager le télérupteur, d'où les pauses.">
        <Row
          label="Lancer"
          icon={
            <RowIcon className={chosen.length === 0 ? 'bg-ios-gray' : 'bg-ios-green'}>
              {start.isPending ? <LoaderCircle className="size-4 animate-spin" /> : <Play className="size-4" fill="currentColor" />}
            </RowIcon>
          }
          onClick={
            chosen.length === 0 || start.isPending
              ? undefined
              : () => start.mutate({ animation: current, moduleIds: chosen.map((m) => m.id), minutes: Number(minutes) })
          }
        />
      </Group>
    </Sheet>
  )
}
