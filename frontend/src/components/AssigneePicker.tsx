import { useTranslation } from 'react-i18next'
import { useCallback, useState } from 'react'
import { anchoredStyle, useAnchoredMenu } from '../hooks/useAnchoredMenu'
import AvatarStack from './AvatarStack'
import UserAvatar from './UserAvatar'
import type { Member } from '../types'

/**
 * Who is in charge of a task -- nobody, one person or several -- as a pill
 * that is also the control that changes it. The menu ticks people on and
 * off and stays open, so several can be picked in one go.
 *
 * @param props the team, the current choice, and what to do on a change
 */
export default function AssigneePicker({
    members,
    value,
    onChange,
    disabled,
    fullWidth = false,
}: {
    /** The project's team, the people a task can be given to. */
    members: Member[]
    /** The ids of the people in charge; empty for nobody. */
    value: string[]
    /** Called with the new list of ids, in the team's order. */
    onChange: (assigneeIds: string[]) => void
    /** Greys the pill out. */
    disabled?: boolean
    /** Fills its row, for the create form, which wants a field that lines up with its other inputs. */
    fullWidth?: boolean
}) {
    const { t } = useTranslation()
    const [open, setOpen] = useState(false)
    const close = useCallback(() => setOpen(false), [])
    const { wrapper, trigger, position } = useAnchoredMenu({ open, onClose: close })
    const chosen = members.filter((m) => value.includes(m.id))

    function toggle(id: string) {
        const next = value.includes(id) ? value.filter((v) => v !== id) : [...value, id]
        onChange(members.filter((m) => next.includes(m.id)).map((m) => m.id))
    }

    return (
        <div className={`relative ${fullWidth ? 'w-full' : ''}`} ref={wrapper}>
            <button
                type="button"
                ref={trigger}
                onClick={() => setOpen((v) => !v)}
                disabled={disabled}
                className={`${
                    fullWidth ? 'w-full h-9 justify-between px-2.5' : 'h-7 pl-1 pr-2.5 max-w-full'
                } flex items-center gap-1.5 rounded-full border text-xs font-medium transition disabled:opacity-60 ${
                    chosen.length > 0
                        ? 'border-blue-200 bg-blue-50 text-blue-800 hover:bg-blue-100'
                        : 'border-dashed border-border-strong bg-surface-muted text-slate-500 hover:border-brand-500'
                }`}
                title={t('tasks.assignee.choose')}
                aria-haspopup="listbox"
                aria-expanded={open}
            >
                <span className="flex items-center gap-1.5 min-w-0">
                    {chosen.length === 0 && (
                        <>
                            <PersonIcon />
                            <span>{t('tasks.assignee.nobody')}</span>
                        </>
                    )}
                    {chosen.length === 1 && (
                        <>
                            <UserAvatar user={chosen[0]} size="sm" />
                            <span className="truncate">{chosen[0].username}</span>
                        </>
                    )}
                    {chosen.length > 1 && (
                        <>
                            <AvatarStack users={chosen} />
                            <span className="truncate">{t('tasks.assignee.count', { count: chosen.length })}</span>
                        </>
                    )}
                </span>
                <span className="text-[9px] leading-none opacity-60">▾</span>
            </button>

            {open && position && (
                <div
                    role="listbox"
                    aria-multiselectable="true"
                    aria-label={t('tasks.assignee.choose')}
                    style={anchoredStyle(position)}
                    className="overflow-y-auto bg-surface border border-border rounded-xl shadow-lg p-1.5 z-50 flex flex-col gap-1"
                >
                    <Option selected={value.length === 0} onPick={() => onChange([])}>
                        <span className="flex items-center gap-2 text-xs text-slate-500">
                            <span className="w-6 h-6 rounded-full border border-dashed border-border-strong flex items-center justify-center">
                                <PersonIcon />
                            </span>
                            {t('tasks.assignee.nobody')}
                        </span>
                    </Option>

                    {members.map((member) => (
                        <Option key={member.id} selected={value.includes(member.id)} onPick={() => toggle(member.id)}>
                            <span className="flex items-center gap-2 min-w-0">
                                <UserAvatar user={member} />
                                <span className="text-xs text-slate-700 truncate">{member.username}</span>
                                {member.suspended && (
                                    <span className="text-[10px] text-red-500 shrink-0">{t('people.suspended')}</span>
                                )}
                            </span>
                        </Option>
                    ))}

                    <button
                        type="button"
                        onClick={close}
                        className="mt-1 h-8 rounded-lg text-xs font-medium text-slate-600 hover:bg-surface-muted transition"
                    >
                        {t('tasks.assignee.done')}
                    </button>
                </div>
            )}
        </div>
    )
}

function Option({
    selected,
    onPick,
    children,
}: {
    selected: boolean
    onPick: () => void
    children: React.ReactNode
}) {
    return (
        <button
            type="button"
            role="option"
            aria-selected={selected}
            onClick={onPick}
            className={`flex items-center justify-between gap-2 px-2 py-1.5 rounded-lg text-left hover:bg-surface-muted transition ${
                selected ? 'bg-surface-muted' : ''
            }`}
        >
            {children}
            <span
                className={`w-4 h-4 rounded border shrink-0 flex items-center justify-center text-[10px] leading-none ${
                    selected ? 'bg-brand-500 border-brand-500 text-white' : 'border-border-strong'
                }`}
                aria-hidden="true"
            >
                {selected ? '✓' : ''}
            </span>
        </button>
    )
}

function PersonIcon() {
    return (
        <svg
            viewBox="0 0 24 24"
            className="w-3.5 h-3.5 shrink-0"
            fill="none"
            stroke="currentColor"
            strokeWidth="2"
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
        >
            <path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2" />
            <circle cx="12" cy="7" r="4" />
        </svg>
    )
}
