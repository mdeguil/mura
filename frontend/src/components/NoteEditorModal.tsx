import { useTranslation } from 'react-i18next'
import { useRef, useState } from 'react'
import { format } from 'date-fns'
import api from '../services/api'
import type { Note, NoteAttachment } from '../types'
import { apiErrorMessage } from '../utils/apiError'
import { currentLanguage } from '../i18n'
import { dateLocale } from '../utils/dates'
import { fileNameFrom, saveBlob } from '../utils/download'
import { ACCEPT, fileProblem } from '../utils/files'
import ConfirmDialog from './ConfirmDialog'
import Modal from './Modal'
import NoteAttachmentList, { type PendingFile } from './NoteAttachmentList'

const MAX_CONTENT = 20000

let pendingCounter = 0

/**
 * Writes a new note or edits one: its title, its text, and its files.
 *
 * On a note that exists, a file is sent as soon as it is picked. On a new
 * one, the files wait and go once the note is created, so that nothing has
 * to be saved twice.
 *
 * @param props the project, the note (none for a new one), and what to do
 *        when it changes or goes
 */
export default function NoteEditorModal({
    projectId,
    note,
    onClose,
    onSaved,
    onDeleted,
}: {
    projectId: string
    /** The note to edit, or null to write a new one. */
    note: Note | null
    onClose: () => void
    /** Called with the note each time the server has changed it. */
    onSaved: (note: Note) => void
    /** Called once the note is deleted. */
    onDeleted: (noteId: string) => void
}) {
    const { t } = useTranslation()
    const [current, setCurrent] = useState<Note | null>(note)
    const [title, setTitle] = useState(note?.title ?? '')
    const [content, setContent] = useState(note?.content ?? '')
    const [pending, setPending] = useState<PendingFile[]>([])
    const [error, setError] = useState('')
    const [fileErrors, setFileErrors] = useState<string[]>([])
    const [saving, setSaving] = useState(false)
    const [dragging, setDragging] = useState(false)
    const [confirming, setConfirming] = useState<{ kind: 'note' } | { kind: 'file'; attachment: NoteAttachment } | null>(null)
    const input = useRef<HTMLInputElement>(null)

    const notesUrl = `/projects/${projectId}/notes`
    const changed = current === null || title !== current.title || content !== (current.content ?? '')
    const uploading = pending.some((p) => p.progress !== undefined)

    function remember(updated: Note) {
        setCurrent(updated)
        onSaved(updated)
    }

    async function upload(noteId: string, item: PendingFile): Promise<Note | null> {
        setPending((prev) => prev.map((p) => (p.key === item.key ? { ...p, progress: 0 } : p)))
        const form = new FormData()
        form.append('file', item.file)
        try {
            const { data } = await api.post<Note>(`${notesUrl}/${noteId}/attachments`, form, {
                onUploadProgress: (event) => {
                    const percent = event.total ? Math.round((event.loaded / event.total) * 100) : 0
                    setPending((prev) => prev.map((p) => (p.key === item.key ? { ...p, progress: percent } : p)))
                },
            })
            return data
        } catch (err) {
            setFileErrors((prev) => [...prev, apiErrorMessage(err, t('notes.files.uploadFailed', { name: item.file.name }))])
            return null
        } finally {
            setPending((prev) => prev.filter((p) => p.key !== item.key))
        }
    }

    /** Sends files one after the other: each answer is the note with that file added. */
    async function uploadAll(noteId: string, items: PendingFile[]) {
        for (const item of items) {
            const updated = await upload(noteId, item)
            if (updated) remember(updated)
        }
    }

    function addFiles(files: FileList | File[]) {
        const accepted: PendingFile[] = []
        const refused: string[] = []
        for (const file of Array.from(files)) {
            const problem = fileProblem(file)
            if (problem) refused.push(t(`notes.files.${problem}`, { name: file.name }))
            else accepted.push({ key: `pending-${++pendingCounter}`, file })
        }
        setFileErrors(refused)
        if (accepted.length === 0) return

        setPending((prev) => [...prev, ...accepted])
        if (current) void uploadAll(current.id, accepted)
    }

    async function handleSubmit(e: React.FormEvent) {
        e.preventDefault()
        setError('')
        setSaving(true)
        try {
            const body = { title, content: content.trim() ? content : null }
            const { data } = current
                ? await api.put<Note>(`${notesUrl}/${current.id}`, body)
                : await api.post<Note>(notesUrl, body)
            remember(data)
            const queued = pending.filter((p) => p.progress === undefined)
            if (!current && queued.length > 0) await uploadAll(data.id, queued)
        } catch (err) {
            setError(apiErrorMessage(err, t('notes.editor.saveFailed')))
        } finally {
            setSaving(false)
        }
    }

    async function handleDownload(attachment: NoteAttachment) {
        if (!current) return
        try {
            const response = await api.get<Blob>(`${notesUrl}/${current.id}/attachments/${attachment.id}`, {
                responseType: 'blob',
            })
            const header = response.headers?.['content-disposition'] as string | undefined
            saveBlob(response.data, fileNameFrom(header, attachment.name))
        } catch (err) {
            setError(apiErrorMessage(err, t('notes.files.downloadFailed')))
        }
    }

    async function confirmDeletion() {
        if (!confirming || !current) return
        try {
            if (confirming.kind === 'note') {
                await api.delete(`${notesUrl}/${current.id}`)
                onDeleted(current.id)
                onClose()
                return
            }
            const { data } = await api.delete<Note>(`${notesUrl}/${current.id}/attachments/${confirming.attachment.id}`)
            remember(data)
        } catch (err) {
            setError(apiErrorMessage(err, confirming.kind === 'note' ? t('notes.deleteFailed') : t('notes.files.deleteFailed')))
        }
        setConfirming(null)
    }

    function handleDrop(e: React.DragEvent) {
        e.preventDefault()
        setDragging(false)
        if (e.dataTransfer.files.length > 0) addFiles(e.dataTransfer.files)
    }

    const fieldClass =
        'w-full rounded-lg border border-border-strong bg-surface-muted px-3 text-sm text-slate-800 placeholder-slate-400 outline-none focus:border-brand-500 transition'

    return (
        <>
            <Modal
                labelledBy="note-editor-title"
                onClose={onClose}
                size="xl"
                className="p-6 max-h-[calc(100dvh-2rem)] overflow-y-auto"
            >
                <h2 id="note-editor-title" className="text-base font-semibold text-slate-800 mb-1">
                    {current ? t('notes.editor.editTitle') : t('notes.editor.newTitle')}
                </h2>
                {current && (
                    <p className="text-xs text-slate-400 mb-4">
                        {t('notes.editor.writtenBy', {
                            author: current.author?.username ?? t('notes.formerMember'),
                            date: format(new Date(current.createdAt), 'dd/MM/yyyy', { locale: dateLocale() }),
                        })}
                    </p>
                )}

                <form onSubmit={handleSubmit} className="flex flex-col gap-4 mt-3">
                    <div>
                        <label htmlFor="note-title" className="block text-xs font-medium text-slate-600 mb-1.5">
                            {t('notes.editor.title')}
                        </label>
                        <input
                            id="note-title"
                            type="text"
                            value={title}
                            onChange={(e) => setTitle(e.target.value)}
                            placeholder={t('notes.editor.titlePlaceholder')}
                            required
                            maxLength={255}
                            autoFocus={!current}
                            className={`${fieldClass} h-9`}
                        />
                    </div>

                    <div>
                        <label htmlFor="note-content" className="block text-xs font-medium text-slate-600 mb-1.5">
                            {t('notes.editor.content')}
                        </label>
                        <textarea
                            id="note-content"
                            value={content}
                            onChange={(e) => setContent(e.target.value)}
                            placeholder={t('notes.editor.contentPlaceholder')}
                            rows={8}
                            maxLength={MAX_CONTENT}
                            className={`${fieldClass} py-2 resize-y min-h-[8rem]`}
                        />
                        <p className="mt-1 text-right text-[11px] text-slate-400">
                            {t('notes.editor.characters', {
                                count: content.length,
                                max: MAX_CONTENT.toLocaleString(currentLanguage() === 'en' ? 'en-GB' : 'fr-FR'),
                            })}
                        </p>
                    </div>

                    <section aria-labelledby="note-files-heading" className="flex flex-col gap-3">
                        <h3 id="note-files-heading" className="text-xs font-medium text-slate-600">
                            {t('notes.files.heading')}
                        </h3>

                        <NoteAttachmentList
                            attachments={current?.attachments ?? []}
                            pending={pending}
                            baseUrl={current ? `${notesUrl}/${current.id}/attachments` : ''}
                            onDownload={(a) => void handleDownload(a)}
                            onRemove={(attachment) => setConfirming({ kind: 'file', attachment })}
                            onRemovePending={(key) => setPending((prev) => prev.filter((p) => p.key !== key))}
                        />

                        <div
                            onDragOver={(e) => {
                                e.preventDefault()
                                setDragging(true)
                            }}
                            onDragLeave={() => setDragging(false)}
                            onDrop={handleDrop}
                            className={`rounded-lg border-2 border-dashed px-4 py-4 text-center text-xs transition ${
                                dragging ? 'border-brand-500 bg-brand-50 text-brand-700' : 'border-border-strong text-slate-500'
                            }`}
                        >
                            <span className="max-sm:hidden">{t('notes.files.drop')} </span>
                            <button
                                type="button"
                                onClick={() => input.current?.click()}
                                className="font-medium text-brand-600 hover:underline max-sm:h-10 max-sm:px-4 max-sm:rounded-lg max-sm:border max-sm:border-border-strong max-sm:no-underline"
                            >
                                <span className="max-sm:hidden">{t('notes.files.browse')}</span>
                                <span className="sm:hidden">📎 {t('notes.files.add')}</span>
                            </button>
                            <p className="mt-1.5 text-[11px] text-slate-400">{t('notes.files.hint')}</p>
                            {!current && pending.length > 0 && (
                                <p className="mt-1 text-[11px] text-slate-500">{t('notes.files.queuedHint')}</p>
                            )}
                            <input
                                ref={input}
                                type="file"
                                multiple
                                accept={ACCEPT}
                                aria-label={t('notes.files.add')}
                                className="sr-only"
                                tabIndex={-1}
                                onChange={(e) => {
                                    if (e.target.files) addFiles(e.target.files)
                                    e.target.value = ''
                                }}
                            />
                        </div>

                        {fileErrors.length > 0 && (
                            <ul className="text-xs text-red-500 bg-red-50 border border-red-100 rounded-lg px-3 py-2 flex flex-col gap-1">
                                {fileErrors.map((message, i) => (
                                    <li key={i}>{message}</li>
                                ))}
                            </ul>
                        )}
                    </section>

                    {error && (
                        <p className="text-xs text-red-500 bg-red-50 border border-red-100 rounded-lg px-3 py-2">{error}</p>
                    )}

                    <div className="flex flex-wrap items-center justify-between gap-2 mt-1">
                        {current ? (
                            <button
                                type="button"
                                onClick={() => setConfirming({ kind: 'note' })}
                                className="h-9 px-3 rounded-lg text-sm font-medium text-red-500 hover:bg-red-50 transition"
                            >
                                {t('notes.editor.delete')}
                            </button>
                        ) : (
                            <span />
                        )}
                        <div className="flex gap-2 ml-auto">
                            <button
                                type="button"
                                onClick={onClose}
                                className="h-9 px-4 rounded-lg text-sm font-medium text-slate-600 hover:bg-surface-muted transition"
                            >
                                {current ? t('common.close') : t('common.cancel')}
                            </button>
                            <button
                                type="submit"
                                disabled={saving || uploading || !changed}
                                className="h-9 px-4 rounded-lg bg-brand-gradient hover:opacity-90 text-white text-sm font-medium transition disabled:opacity-60"
                            >
                                {saving
                                    ? t('notes.editor.saving')
                                    : current
                                      ? t('notes.editor.save')
                                      : t('notes.editor.create')}
                            </button>
                        </div>
                    </div>
                </form>
            </Modal>

            {confirming && current && (
                <ConfirmDialog
                    title={
                        confirming.kind === 'note'
                            ? t('notes.confirmDeleteNote.title', { title: current.title })
                            : t('notes.confirmDeleteFile.title', { name: confirming.attachment.name })
                    }
                    body={confirming.kind === 'note' ? t('notes.confirmDeleteNote.body') : t('notes.confirmDeleteFile.body')}
                    confirmLabel={
                        confirming.kind === 'note' ? t('notes.confirmDeleteNote.confirm') : t('notes.confirmDeleteFile.confirm')
                    }
                    onCancel={() => setConfirming(null)}
                    onConfirm={confirmDeletion}
                />
            )}
        </>
    )
}
