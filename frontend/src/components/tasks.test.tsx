import { describe, expect, it, vi } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import TaskBoard from './TaskBoard'
import TaskDetailModal from './TaskDetailModal'
import { member, task, user } from '../test/fixtures'

vi.mock('../services/api')

const alice = user('alice')

describe('TaskDetailModal', () => {
    it('saves a new priority with the dates and the responsable', async () => {
        const u = userEvent.setup()
        const onSave = vi.fn().mockResolvedValue(null)
        render(
            <TaskDetailModal
                task={task('Maquettes')}
                projectId="p1"
                members={[member(alice)]}
                onClose={() => {}}
                onSave={onSave}
                onSubtaskAdded={vi.fn()}
                onSubtaskToggled={vi.fn()}
                onSubtaskDeleted={vi.fn()}
            />
        )

        await u.click(screen.getByRole('button', { name: /Priorité/ }))
        await u.click(screen.getByRole('option', { name: /Urgente/ }))
        await u.click(screen.getByRole('button', { name: 'Enregistrer' }))

        expect(onSave).toHaveBeenCalledWith(expect.any(String), expect.objectContaining({ priority: 'URGENTE' }))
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
