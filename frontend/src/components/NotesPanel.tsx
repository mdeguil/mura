import { useTranslation } from 'react-i18next'
import { useState } from 'react'
import { format } from 'date-fns'
import { useApiQuery } from '../hooks/useApiQuery'
import type { Note } from '../types'
import { dateLocale } from '../utils/dates'
import ErrorMessage from './ErrorMessage'
import NoteEditorModal from './NoteEditorModal'

const EMPTY: Note[] = []

const lastEditedFirst = (a: Note, b: Note) => b.updatedAt.localeCompare(a.updatedAt)

/**
 * A project's Notes tab: its notes as cards, the last edited first, and
 * the editor to write or open one. The notes are read when the tab opens,
 * not with the rest of the project.
 *
 * @param props the project
 */
export default function NotesPanel({ projectId }: { projectId: string }) {
    const { t } = useTranslation()
    const { data: notes, setData: setNotes, loading, error } = useApiQuery<Note[]>(
        `/projects/${projectId}/notes`,
        EMPTY,
        t('notes.loadFailed')
    )
    const [editing, setEditing] = useState<Note | 'new' | null>(null)

    function handleSaved(saved: Note) {
        setNotes((prev) => [saved, ...prev.filter((n) => n.id !== saved.id)].sort(lastEditedFirst))
    }

    return (
        <>
            <div className="flex flex-wrap items-center justify-between gap-2 mb-4">
                <h2 className="text-sm font-semibold text-slate-800">{t('notes.count', { count: notes.length })}</h2>
                <button
                    onClick={() => setEditing('new')}
                    className="h-8 px-3 rounded-lg bg-brand-gradient hover:opacity-90 text-white text-xs font-medium transition"
                >
                    {t('notes.new')}
                </button>
            </div>

            {error && <ErrorMessage className="mb-4">{error}</ErrorMessage>}

            {loading && notes.length === 0 ? (
                <p className="text-sm text-slate-400">{t('notes.loading')}</p>
            ) : notes.length === 0 && !error ? (
                <p className="text-sm text-slate-500 max-w-prose">{t('notes.empty')}</p>
            ) : (
                <ul className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-3">
                    {notes.map((note) => (
                        <li key={note.id}>
                            <button
                                onClick={() => setEditing(note)}
                                className="w-full h-full text-left rounded-xl border border-border bg-surface hover:border-brand-500 hover:shadow-sm transition p-4 flex flex-col gap-2"
                            >
                                <span className="text-sm font-semibold text-slate-800 break-words">{note.title}</span>
                                {note.content && (
                                    <span className="text-xs text-slate-500 whitespace-pre-line line-clamp-4 break-words">
                                        {note.content}
                                    </span>
                                )}
                                <span className="mt-auto pt-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-[11px] text-slate-400">
                                    <span>
                                        {t('notes.byLine', {
                                            author: note.author?.username ?? t('notes.formerMember'),
                                            date: format(new Date(note.updatedAt), 'dd/MM/yyyy', { locale: dateLocale() }),
                                        })}
                                    </span>
                                    {note.attachments.length > 0 && (
                                        <span>📎 {t('notes.fileCount', { count: note.attachments.length })}</span>
                                    )}
                                </span>
                            </button>
                        </li>
                    ))}
                </ul>
            )}

            {editing && (
                <NoteEditorModal
                    projectId={projectId}
                    note={editing === 'new' ? null : editing}
                    onClose={() => setEditing(null)}
                    onSaved={handleSaved}
                    onDeleted={(noteId) => setNotes((prev) => prev.filter((n) => n.id !== noteId))}
                />
            )}
        </>
    )
}
