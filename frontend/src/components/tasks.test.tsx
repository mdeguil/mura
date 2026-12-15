import { beforeEach, describe, expect, it, vi } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import api from '../services/api'
import TaskBoard from './TaskBoard'
import TaskDetailModal from './TaskDetailModal'
import { member, task, user } from '../test/fixtures'
import type { Subtask, Task } from '../types'

vi.mock('../services/api')

const alice = user('alice')
const bob = user('bob')
const carol = user('carol')

function subtask(name: string, done = false): Subtask {
    return { id: `sub-${name}`, name, done }
}

/** The dialog with a parent that keeps the task up to date, as ProjectPage does. */
function Dialog({ initial, onSave }: { initial: Task; onSave: (id: string, changes: object) => Promise<string | null> }) {
    const [current, setCurrent] = useState(initial)
    return (
        <TaskDetailModal
            task={current}
            projectId="p1"
            members={[member(alice), member(bob), member(carol)]}
            onClose={() => {}}
            onSave={onSave}
            onTaskChanged={setCurrent}
        />
    )
}

describe('TaskDetailModal', () => {
    beforeEach(() => {
        vi.mocked(api.put).mockReset()
        vi.mocked(api.patch).mockReset()
    })

    it('saves a new name, description, status and priority together', async () => {
        const user = userEvent.setup()
        const onSave = vi.fn().mockResolvedValue(null)
        render(<Dialog initial={task('Maquettes', { status: 'TERMINE' })} onSave={onSave} />)

        const name = screen.getByRole('textbox', { name: 'Nom de la tâche' })
        await user.clear(name)
        await user.type(name, 'Maquettes v2')
        await user.type(screen.getByRole('textbox', { name: 'Description' }), 'Avec la charte')
        await user.selectOptions(screen.getByRole('combobox', { name: 'Statut' }), 'EN_COURS')
        await user.click(screen.getByRole('button', { name: /Priorité/ }))
        await user.click(screen.getByRole('option', { name: /Urgente/ }))
        await user.click(screen.getByRole('button', { name: 'Enregistrer' }))

        expect(onSave).toHaveBeenCalledWith(
            expect.any(String),
            expect.objectContaining({
                name: 'Maquettes v2',
                description: 'Avec la charte',
                status: 'EN_COURS',
                priority: 'URGENTE',
            })
        )
    })

    it('will not mark the task done while a subtask is open', async () => {
        const user = userEvent.setup()
        const onSave = vi.fn()
        render(<Dialog initial={task('Maquettes', { subtasks: [subtask('Relire')] })} onSave={onSave} />)

        await user.selectOptions(screen.getByRole('combobox', { name: 'Statut' }), 'TERMINE')
        await user.click(screen.getByRole('button', { name: 'Enregistrer' }))

        expect(screen.getByRole('alert')).toHaveTextContent('Toutes les sous-tâches doivent être cochées')
        expect(onSave).not.toHaveBeenCalled()
    })

    it('renames a subtask in place', async () => {
        const user = userEvent.setup()
        const initial = task('Maquettes', { subtasks: [subtask('Relire')] })
        vi.mocked(api.put).mockResolvedValue({ data: { ...initial, subtasks: [subtask('Relire la v2')] } })
        render(<Dialog initial={initial} onSave={vi.fn()} />)

        await user.click(screen.getByRole('button', { name: 'Relire' }))
        const field = screen.getByRole('textbox', { name: 'Renommer la sous-tâche' })
        await user.clear(field)
        await user.type(field, 'Relire la v2{Enter}')

        expect(api.put).toHaveBeenCalledWith('/projects/p1/tasks/' + initial.id + '/subtasks/sub-Relire', {
            name: 'Relire la v2',
        })
        expect(await screen.findByRole('button', { name: 'Relire la v2' })).toBeInTheDocument()
    })

    it('follows the task when reopening a subtask sends it back to En cours', async () => {
        const user = userEvent.setup()
        const initial = task('Maquettes', { status: 'TERMINE', subtasks: [subtask('Relire', true)] })
        vi.mocked(api.patch).mockResolvedValue({
            data: { ...initial, status: 'EN_COURS', subtasks: [subtask('Relire', false)] },
        })
        render(<Dialog initial={initial} onSave={vi.fn()} />)

        await user.click(screen.getByRole('checkbox', { name: 'Relire' }))

        expect(await screen.findByRole('combobox', { name: 'Statut' })).toHaveValue('EN_COURS')
        expect(screen.queryByText('Modifications non enregistrées')).not.toBeInTheDocument()
    })

    it('lists every status change, back included', () => {
        render(
            <Dialog
                initial={task('Maquettes', {
                    statusHistory: [
                        { id: 'h1', fromStatus: null, toStatus: 'A_FAIRE', changedAt: '2026-03-01T09:00:00Z' },
                        { id: 'h2', fromStatus: 'A_FAIRE', toStatus: 'TERMINE', changedAt: '2026-03-02T09:00:00Z' },
                        { id: 'h3', fromStatus: 'TERMINE', toStatus: 'EN_COURS', changedAt: '2026-03-03T09:00:00Z' },
                    ],
                })}
                onSave={vi.fn()}
            />
        )

        expect(screen.getByText('Créée en « À faire »')).toBeInTheDocument()
        expect(screen.getByText('À faire → Terminé')).toBeInTheDocument()
        expect(screen.getByText('Terminé → En cours')).toBeInTheDocument()
    })
})

describe('several people in charge', () => {
    it('picks several people in one go and saves them all', async () => {
        const user = userEvent.setup()
        const onSave = vi.fn().mockResolvedValue(null)
        render(<Dialog initial={task('Maquettes', { assignees: [alice] })} onSave={onSave} />)

        await user.click(screen.getByRole('button', { name: /alice/ }))
        await user.click(screen.getByRole('option', { name: /carol/ }))
        await user.click(screen.getByRole('option', { name: /bob/ }))
        expect(screen.getByRole('option', { name: /alice/ })).toHaveAttribute('aria-selected', 'true')
        await user.click(screen.getByRole('button', { name: 'OK' }))
        expect(screen.getByText('3 responsables')).toBeInTheDocument()
        await user.click(screen.getByRole('button', { name: 'Enregistrer' }))

        expect(onSave).toHaveBeenCalledWith(
            expect.any(String),
            expect.objectContaining({ assigneeIds: [alice.id, bob.id, carol.id] })
        )
    })

    it('leaves the task to nobody', async () => {
        const user = userEvent.setup()
        const onSave = vi.fn().mockResolvedValue(null)
        render(<Dialog initial={task('Maquettes', { assignees: [alice, bob] })} onSave={onSave} />)

        await user.click(screen.getByRole('button', { name: /2 responsables/ }))
        await user.click(screen.getByRole('option', { name: /Personne/ }))
        await user.click(screen.getByRole('button', { name: 'Enregistrer' }))

        expect(onSave).toHaveBeenCalledWith(expect.any(String), expect.objectContaining({ assigneeIds: [] }))
    })

    it('shows everyone in charge on the card', () => {
        render(
            <TaskBoard
                tasks={[task('Maquettes', { assignees: [alice, bob, carol, user('dave')] })]}
                archivedTasks={[]}
                onStatusChange={vi.fn()}
                onArchive={vi.fn()}
                onRestore={vi.fn()}
                onDeletePermanently={vi.fn()}
                onOpenTask={vi.fn()}
            />
        )

        expect(screen.getByText('alice, bob, carol, dave')).toBeInTheDocument()
        expect(screen.getByText('+1')).toBeInTheDocument()
    })
})

describe('TaskBoard', () => {
    it('shows the most pressing tasks first, with their priority', () => {
        render(
            <TaskBoard
                tasks={[
                    task('Plus tard', { priority: 'BASSE', startDate: '2026-01-01' }),
                    task('Courant', { startDate: '2026-01-02' }),
                    task('Le feu', { priority: 'URGENTE', startDate: '2026-02-01' }),
                ]}
                archivedTasks={[]}
                onStatusChange={vi.fn()}
                onArchive={vi.fn()}
                onRestore={vi.fn()}
                onDeletePermanently={vi.fn()}
                onOpenTask={vi.fn()}
            />
        )

        const column = screen.getByText('À faire (3)').parentElement!
        const names = within(column)
            .getAllByText(/Plus tard|Courant|Le feu/)
            .map((el) => el.textContent)
        expect(names).toEqual(['Le feu', 'Courant', 'Plus tard'])
        expect(within(column).getByText('Urgente')).toBeInTheDocument()
        expect(within(column).getByText('Basse')).toBeInTheDocument()
        expect(within(column).queryByText('Normale')).not.toBeInTheDocument()
    })
})
