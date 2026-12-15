import { useTranslation } from 'react-i18next'
import { useCallback, useState } from 'react'
import { anchoredStyle, useAnchoredMenu } from '../hooks/useAnchoredMenu'
import type { TaskPriority } from '../types'
import { TASK_PRIORITIES, TASK_PRIORITY_CLASSES, TASK_PRIORITY_ICONS, TASK_PRIORITY_LABELS } from '../utils/taskMeta'

/**
 * A task's priority, as a pill that is also the control that changes it,
 * like the responsable's.
 *
 * @param props the current priority and what to do on a change
 */
export default function PriorityPicker({
    value,
    onChange,
    disabled,
    fullWidth = false,
}: {
    /** The current priority. */
    value: TaskPriority
    /** Called with the priority picked. */
    onChange: (priority: TaskPriority) => void
    /** Greys the pill out. */
    disabled?: boolean
    /** Fills its row, for the create form. */
    fullWidth?: boolean
}) {
    const { t } = useTranslation()
    const [open, setOpen] = useState(false)
    const close = useCallback(() => setOpen(false), [])
    const { wrapper, trigger, position } = useAnchoredMenu({ open, onClose: close, minWidth: 160 })

    function pick(next: TaskPriority) {
        setOpen(false)
        if (next !== value) onChange(next)
    }

    return (
        <div className={`relative ${fullWidth ? 'w-full' : ''}`} ref={wrapper}>
            <button
                type="button"
                ref={trigger}
                onClick={() => setOpen((v) => !v)}
                disabled={disabled}
                className={`${
                    fullWidth ? 'w-full h-9 justify-between px-2.5' : 'h-7 px-2.5'
                } flex items-center gap-1.5 rounded-full border text-xs font-medium transition disabled:opacity-60 ${TASK_PRIORITY_CLASSES[value]}`}
                title={t('tasks.priority.choose')}
                aria-label={`${t('tasks.priority.label')} : ${TASK_PRIORITY_LABELS[value]}`}
                aria-haspopup="listbox"
                aria-expanded={open}
            >
                <span className="flex items-center gap-1.5">
                    <span aria-hidden="true">{TASK_PRIORITY_ICONS[value]}</span>
                    {TASK_PRIORITY_LABELS[value]}
                </span>
                <span className="text-[9px] leading-none opacity-60">▾</span>
            </button>

            {open && position && (
                <div
                    role="listbox"
                    aria-label={t('tasks.priority.label')}
                    style={anchoredStyle(position)}
                    className="overflow-y-auto bg-surface border border-border rounded-xl shadow-lg p-1.5 z-50 flex flex-col gap-1"
                >
                    {TASK_PRIORITIES.map((priority) => (
                        <button
                            key={priority}
                            type="button"
                            role="option"
                            aria-selected={priority === value}
                            onClick={() => pick(priority)}
                            className={`flex items-center justify-between gap-2 px-2 py-1.5 rounded-lg text-left hover:bg-surface-muted transition ${
                                priority === value ? 'bg-surface-muted' : ''
                            }`}
                        >
                            <span
                                className={`flex items-center gap-1.5 px-2 py-0.5 rounded-full border text-xs font-medium ${TASK_PRIORITY_CLASSES[priority]}`}
                            >
                                <span aria-hidden="true">{TASK_PRIORITY_ICONS[priority]}</span>
                                {TASK_PRIORITY_LABELS[priority]}
                            </span>
                            {priority === value && <span className="text-xs text-slate-400 leading-none">✓</span>}
                        </button>
                    ))}
                </div>
            )}
        </div>
    )
}
