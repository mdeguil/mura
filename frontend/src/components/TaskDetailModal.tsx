import { useTranslation } from 'react-i18next'
import { useEffect, useRef, useState } from 'react'
import { format } from 'date-fns'
import { DragDropContext, Draggable, Droppable, type DropResult } from '@hello-pangea/dnd'
import { dateLocale } from '../utils/dates'
import api from '../services/api'
import AssigneePicker from './AssigneePicker'
import Modal from './Modal'
import PriorityPicker from './PriorityPicker'
import type { Member, Subtask, Task, TaskPriority, TaskStatus } from '../types'
import { apiErrorMessage } from '../utils/apiError'
import type { TaskChanges } from '../utils/taskPayload'
import { TASK_STATUS_BAR_CLASSES, TASK_STATUS_CLASSES, TASK_STATUS_LABELS, TASK_STATUSES } from '../utils/taskMeta'

/** Whether a list of ids names the same people as a list of users, in any order. */
function sameIds(ids: string[], users: { id: string }[]) {
    return ids.length === users.length && users.every((u) => ids.includes(u.id))
}

const FIELD =
    'rounded-lg border border-border-strong bg-surface-muted text-sm text-slate-800 placeholder-slate-400 outline-none focus:border-brand-500 transition disabled:opacity-60'

/**
 * The dialog of one task. Its name, description, status, priority, dates
 * and responsable are edited together and saved with one button; its
 * subtasks are added, renamed, reordered, ticked and deleted on the spot.
 *
 * @param props the task, its project's team and what to do as it changes
 */
export default function TaskDetailModal({
    task,
    projectId,
    members,
    onClose,
    onSave,
    onTaskChanged,
}: {
    /** The task shown. */
    task: Task
    /** The id of the project it belongs to. */
    projectId: string
    /** The project's team, to pick the responsable from. */
    members: Member[]
    /** Called to close the dialog. */
    onClose: () => void
    /** Saves the task's fields; resolves to what went wrong, or `null` once saved. */
    onSave: (taskId: string, changes: TaskChanges) => Promise<string | null>
    /** Called with the task as the server returns it after a change to its subtasks. */
    onTaskChanged: (task: Task) => void
}) {
    const { t } = useTranslation()

    const [name, setName] = useState(task.name)
    const [description, setDescription] = useState(task.description ?? '')
    const [status, setStatus] = useState<TaskStatus>(task.status)
    const [priority, setPriority] = useState<TaskPriority>(task.priority)
    const [start, setStart] = useState(task.startDate)
    const [end, setEnd] = useState(task.endDate)
    const [assigneeIds, setAssigneeIds] = useState(() => task.assignees.map((a) => a.id))
    const [formError, setFormError] = useState('')
    const [saving, setSaving] = useState(false)

    const [newSubtask, setNewSubtask] = useState('')
    const [adding, setAdding] = useState(false)
    const [subtaskError, setSubtaskError] = useState('')
    const [editingSubtaskId, setEditingSubtaskId] = useState<string | null>(null)
    const [subtaskDraft, setSubtaskDraft] = useState('')
    const [order, setOrder] = useState<Subtask[] | null>(null)
    const subtasks = order ?? task.subtasks

    const doneCount = task.subtasks.filter((s) => s.done).length
    const openSubtasks = task.subtasks.length - doneCount

    // When the task changes under the form -- a subtask reopened sends it
    // back to En cours, a save comes back -- the fields the person has not
    // touched follow it; those they are editing keep their draft.
    const previous = useRef(task)
    useEffect(() => {
        const was = previous.current
        previous.current = task
        if (was === task) return
        setName((v) => (v === was.name ? task.name : v))
        setDescription((v) => (v === (was.description ?? '') ? (task.description ?? '') : v))
        setStatus((v) => (v === was.status ? task.status : v))
        setPriority((v) => (v === was.priority ? task.priority : v))
        setStart((v) => (v === was.startDate ? task.startDate : v))
        setEnd((v) => (v === was.endDate ? task.endDate : v))
        setAssigneeIds((v) => (sameIds(v, was.assignees) ? task.assignees.map((a) => a.id) : v))
    }, [task])

    const changed =
        name !== task.name ||
        description !== (task.description ?? '') ||
        status !== task.status ||
        priority !== task.priority ||
        start !== task.startDate ||
        end !== task.endDate ||
        !sameIds(assigneeIds, task.assignees)

    function discard() {
        setName(task.name)
        setDescription(task.description ?? '')
        setStatus(task.status)
        setPriority(task.priority)
        setStart(task.startDate)
        setEnd(task.endDate)
        setAssigneeIds(task.assignees.map((a) => a.id))
        setFormError('')
    }

    async function save(e: React.FormEvent) {
        e.preventDefault()

        if (!name.trim()) {
            setFormError(t('taskDetail.nameRequired'))
            return
        }
        if (!start || !end) {
            setFormError(t('taskDetail.datesRequired'))
            return
        }
        if (end < start) {
            setFormError(t('taskDetail.endBeforeStart'))
            return
        }
        if (status === 'TERMINE' && task.status !== 'TERMINE' && openSubtasks > 0) {
            setFormError(t('taskDetail.subtasksFirst'))
            return
        }

        setFormError('')
        setSaving(true)
        try {
            const problem = await onSave(task.id, {
                name: name.trim(),
                description,
                status,
                priority,
                startDate: start,
                endDate: end,
                assigneeIds,
            })
            if (problem) setFormError(problem)
        } finally {
            setSaving(false)
        }
    }

    async function subtaskChange(action: () => Promise<{ data: Task }>, fallback: string) {
        setSubtaskError('')
        try {
            const { data } = await action()
            onTaskChanged(data)
            return true
        } catch (err) {
            setSubtaskError(apiErrorMessage(err, fallback))
            return false
        }
    }

    const subtasksUrl = `/projects/${projectId}/tasks/${task.id}/subtasks`

    async function handleAddSubtask(e: React.FormEvent) {
        e.preventDefault()
        if (!newSubtask.trim()) return

        setAdding(true)
        const added = await subtaskChange(() => api.post<Task>(subtasksUrl, { name: newSubtask.trim() }), t('taskDetail.addFailed'))
        if (added) setNewSubtask('')
        setAdding(false)
    }

    function handleToggle(subtask: Subtask) {
        void subtaskChange(() => api.patch<Task>(`${subtasksUrl}/${subtask.id}/toggle`), t('taskDetail.toggleFailed'))
    }

    function handleDelete(subtaskId: string) {
        void subtaskChange(() => api.delete<Task>(`${subtasksUrl}/${subtaskId}`), t('taskDetail.deleteFailed'))
    }

    function startRenaming(subtask: Subtask) {
        setEditingSubtaskId(subtask.id)
        setSubtaskDraft(subtask.name)
    }

    async function finishRenaming(subtask: Subtask) {
        const next = subtaskDraft.trim()
        setEditingSubtaskId(null)
        if (!next || next === subtask.name) return

        await subtaskChange(() => api.put<Task>(`${subtasksUrl}/${subtask.id}`, { name: next }), t('taskDetail.renameFailed'))
    }

    async function handleDragEnd(result: DropResult) {
        const to = result.destination?.index
        const from = result.source.index
        if (to === undefined || to === from) return

        const next = [...subtasks]
        const [moved] = next.splice(from, 1)
        next.splice(to, 0, moved)
        setOrder(next)
        await subtaskChange(
            () => api.put<Task>(`${subtasksUrl}/order`, { subtaskIds: next.map((s) => s.id) }),
            t('taskDetail.reorderFailed')
        )
        setOrder(null)
    }

    return (
        <Modal labelledBy="task-detail-title" onClose={onClose} size="xl" className="p-6 max-h-[85vh] overflow-y-auto">
            <form id="task-edit" onSubmit={save} noValidate>
                <div className="flex items-start justify-between gap-4">
                    <h2 id="task-detail-title" className="sr-only">
                        {task.name}
                    </h2>
                    <input
                        value={name}
                        onChange={(e) => setName(e.target.value)}
                        disabled={saving}
                        maxLength={255}
                        aria-label={t('taskDetail.name')}
                        className="flex-1 min-w-0 -mx-2 px-2 h-9 rounded-lg border border-transparent bg-transparent text-base font-semibold text-slate-800 outline-none hover:border-border focus:border-brand-500 focus:bg-surface-muted transition"
                    />
                    <button
                        type="button"
                        onClick={onClose}
                        className="text-slate-400 hover:text-slate-600 transition text-sm leading-none shrink-0 mt-2.5"
                        aria-label={t('common.close')}
                    >
                        ✕
                    </button>
                </div>

                <div className="flex flex-wrap items-end gap-3 mt-3">
                    <div>
                        <label htmlFor="task-status" className="block text-[11px] font-medium text-slate-500 mb-1">
                            {t('taskDetail.status')}
                        </label>
                        <select
                            id="task-status"
                            value={status}
                            disabled={saving}
                            onChange={(e) => setStatus(e.target.value as TaskStatus)}
                            className={`h-9 rounded-full border-0 px-3 text-xs font-medium outline-none focus:ring-2 focus:ring-brand-500 ${TASK_STATUS_CLASSES[status]}`}
                        >
                            {TASK_STATUSES.map((s) => (
                                <option key={s} value={s}>
                                    {TASK_STATUS_LABELS[s]}
                                </option>
                            ))}
                        </select>
                    </div>

                    <div>
                        <span className="block text-[11px] font-medium text-slate-500 mb-1">{t('tasks.priority.label')}</span>
                        <div className="h-9 flex items-center">
                            <PriorityPicker value={priority} onChange={setPriority} disabled={saving} />
                        </div>
                    </div>

                    <div>
                        <label htmlFor="task-start" className="block text-[11px] font-medium text-slate-500 mb-1">
                            {t('taskDetail.start')}
                        </label>
                        <input
                            id="task-start"
                            type="date"
                            value={start}
                            disabled={saving}
                            onChange={(e) => setStart(e.target.value)}
                            className={`h-9 px-2.5 ${FIELD}`}
                        />
                    </div>

                    <span className="hidden sm:inline text-slate-400 mb-2" aria-hidden="true">→</span>

                    <div>
                        <label htmlFor="task-end" className="block text-[11px] font-medium text-slate-500 mb-1">
                            {t('taskDetail.end')}
                        </label>
                        <input
                            id="task-end"
                            type="date"
                            value={end}
                            disabled={saving}
                            min={start}
                            onChange={(e) => setEnd(e.target.value)}
                            className={`h-9 px-2.5 ${FIELD}`}
                        />
                    </div>
                </div>

                <div className="flex items-center gap-2 mt-3">
                    <span className="text-xs font-medium text-slate-500">{t('taskDetail.assignee')}</span>
                    <AssigneePicker members={members} value={assigneeIds} onChange={setAssigneeIds} />
                </div>

                <label htmlFor="task-description" className="block text-[11px] font-medium text-slate-500 mt-4 mb-1">
                    {t('taskDetail.description')}
                </label>
                <textarea
                    id="task-description"
                    value={description}
                    disabled={saving}
                    onChange={(e) => setDescription(e.target.value)}
                    placeholder={t('taskDetail.descriptionPlaceholder')}
                    rows={3}
                    maxLength={2000}
                    className={`w-full px-3 py-2 resize-y ${FIELD}`}
                />

                {formError && (
                    <p role="alert" className="text-xs text-red-600 mt-2">
                        {formError}
                    </p>
                )}

                <div className="flex items-center gap-2 mt-3">
                    <button
                        type="submit"
                        disabled={saving || !changed}
                        className="h-9 px-4 rounded-lg bg-brand-500 hover:bg-brand-600 text-ink text-xs font-medium transition disabled:opacity-40"
                    >
                        {saving ? t('common.saving') : t('common.save')}
                    </button>
                    <button
                        type="button"
                        onClick={discard}
                        disabled={saving || !changed}
                        className="h-9 px-4 rounded-lg text-xs font-medium text-slate-500 hover:bg-surface-muted transition disabled:opacity-40"
                    >
                        {t('common.cancel')}
                    </button>
                    {changed && !formError && <span className="text-xs text-slate-400">{t('taskDetail.unsaved')}</span>}
                </div>
            </form>

            <div className="mt-6 pt-6 border-t border-border">
                <h3 className="text-xs font-medium text-slate-500 mb-3">
                    {t('taskDetail.subtasks', { done: doneCount, total: task.subtasks.length })}
                </h3>

                <DragDropContext onDragEnd={(result) => void handleDragEnd(result)}>
                    <Droppable droppableId={`subtasks-${task.id}`}>
                        {(drop) => (
                            <ul ref={drop.innerRef} {...drop.droppableProps} className="flex flex-col">
                                {subtasks.map((subtask, index) => (
                                    <Draggable key={subtask.id} draggableId={subtask.id} index={index}>
                                        {(drag, snapshot) => (
                                            <li
                                                ref={drag.innerRef}
                                                {...drag.draggableProps}
                                                className={`flex items-center gap-2 py-1 rounded-lg ${
                                                    snapshot.isDragging ? 'bg-surface shadow-md ring-1 ring-border' : ''
                                                }`}
                                            >
                                                <span
                                                    {...drag.dragHandleProps}
                                                    aria-label={t('taskDetail.moveSubtask', { name: subtask.name })}
                                                    title={t('taskDetail.moveSubtaskHint')}
                                                    className="w-6 h-8 flex items-center justify-center text-slate-300 hover:text-slate-500 cursor-grab shrink-0 select-none"
                                                >
                                                    ⠿
                                                </span>
                                                <input
                                                    type="checkbox"
                                                    checked={subtask.done}
                                                    onChange={() => handleToggle(subtask)}
                                                    aria-label={subtask.name}
                                                    className="w-4 h-4 rounded accent-brand-500 shrink-0"
                                                />
                                                {editingSubtaskId === subtask.id ? (
                                                    <input
                                                        autoFocus
                                                        value={subtaskDraft}
                                                        maxLength={255}
                                                        aria-label={t('taskDetail.renameSubtask')}
                                                        onChange={(e) => setSubtaskDraft(e.target.value)}
                                                        onBlur={() => void finishRenaming(subtask)}
                                                        onKeyDown={(e) => {
                                                            if (e.key === 'Enter') {
                                                                e.preventDefault()
                                                                e.currentTarget.blur()
                                                            } else if (e.key === 'Escape') {
                                                                e.stopPropagation()
                                                                setEditingSubtaskId(null)
                                                            }
                                                        }}
                                                        className={`flex-1 min-w-0 h-8 px-2 ${FIELD}`}
                                                    />
                                                ) : (
                                                    <button
                                                        type="button"
                                                        onClick={() => startRenaming(subtask)}
                                                        title={t('taskDetail.renameSubtask')}
                                                        className={`flex-1 min-w-0 text-left text-sm px-2 py-1 rounded-lg hover:bg-surface-muted transition break-words ${
                                                            subtask.done ? 'text-slate-400 line-through' : 'text-slate-700'
                                                        }`}
                                                    >
                                                        {subtask.name}
                                                    </button>
                                                )}
                                                <button
                                                    type="button"
                                                    onClick={() => handleDelete(subtask.id)}
                                                    className="w-8 h-8 flex items-center justify-center rounded-lg text-slate-300 hover:text-red-500 hover:bg-surface-muted transition text-xs leading-none shrink-0"
                                                    aria-label={t('taskDetail.deleteSubtask')}
                                                >
                                                    ✕
                                                </button>
                                            </li>
                                        )}
                                    </Draggable>
                                ))}
                                {drop.placeholder}
                            </ul>
                        )}
                    </Droppable>
                </DragDropContext>
                {task.subtasks.length === 0 && <p className="text-xs text-slate-400 italic">{t('taskDetail.noSubtask')}</p>}

                {subtaskError && (
                    <p role="alert" className="text-xs text-red-600 mt-3">
                        {subtaskError}
                    </p>
                )}

                <form onSubmit={handleAddSubtask} className="flex gap-2 mt-3">
                    <input
                        type="text"
                        value={newSubtask}
                        onChange={(e) => setNewSubtask(e.target.value)}
                        placeholder={t('taskDetail.addSubtask')}
                        maxLength={255}
                        className={`flex-1 min-w-0 h-8 px-2.5 ${FIELD}`}
                    />
                    <button
                        type="submit"
                        disabled={adding || !newSubtask.trim()}
                        className="h-8 px-3 rounded-lg bg-brand-gradient hover:opacity-90 text-white text-xs font-medium transition disabled:opacity-60"
                    >
                        {t('taskDetail.add')}
                    </button>
                </form>

                {openSubtasks > 0 && task.status !== 'TERMINE' && (
                    <p className="text-xs text-slate-400 mt-3">{t('taskDetail.subtasksFirst')}</p>
                )}
            </div>

            <div className="mt-6 pt-6 border-t border-border">
                <h3 className="text-xs font-medium text-slate-500 mb-3">{t('taskDetail.history')}</h3>
                <ol className="flex flex-col gap-2">
                    {task.statusHistory.map((change) => (
                        <li key={change.id} className="flex items-center gap-2 text-xs">
                            <span className={`w-2 h-2 rounded-full shrink-0 ${TASK_STATUS_BAR_CLASSES[change.toStatus]}`} />
                            <span className="text-slate-600">
                                {change.fromStatus === null
                                    ? t('taskDetail.createdAs', { status: TASK_STATUS_LABELS[change.toStatus] })
                                    : t('taskDetail.movedTo', {
                                          from: TASK_STATUS_LABELS[change.fromStatus],
                                          to: TASK_STATUS_LABELS[change.toStatus],
                                      })}
                            </span>
                            <span className="text-slate-400 ml-auto shrink-0">
                                {format(new Date(change.changedAt), 'dd/MM/yyyy HH:mm', { locale: dateLocale() })}
                            </span>
                        </li>
                    ))}
                </ol>
            </div>
        </Modal>
    )
}
