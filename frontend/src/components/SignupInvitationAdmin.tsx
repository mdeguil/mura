import { Trans, useTranslation } from 'react-i18next'
import React, { useState } from 'react'
import { format } from 'date-fns'
import api from '../services/api'
import { apiErrorMessage } from '../utils/apiError'
import { dateLocale } from '../utils/dates'
import { useApiQuery } from '../hooks/useApiQuery'
import ConfirmDialog from './ConfirmDialog'
import ErrorMessage from './ErrorMessage'
import type { RegistrationMode, SignupInvitation, SignupInvitationStatus } from '../types'

const BADGE: Record<SignupInvitationStatus, string> = {
    PENDING: 'border-blue-200 bg-blue-50 text-blue-700',
    USED: 'border-emerald-200 bg-emerald-50 text-emerald-700',
    EXPIRED: 'border-border-strong bg-surface-muted text-slate-500',
}

/**
 * The Invitations tab of the administration: whether sign-up is open or by
 * invitation, a form to mail an address its link, and every invitation
 * sent, with who sent it and the account it made. A link not used yet can
 * be cancelled; sending again to the same address replaces it.
 */
export default function SignupInvitationAdmin() {
    const { t } = useTranslation()
    const { data: registration } = useApiQuery<{ mode?: RegistrationMode }>('/auth/registration', {}, '')
    const {
        data: invitations,
        setData: setInvitations,
        loading,
        error: loadError,
        reload,
    } = useApiQuery<SignupInvitation[]>('/admin/signup-invitations', [], t('admin.invitations.loadFailed'))
    const [email, setEmail] = useState('')
    const [sending, setSending] = useState(false)
    const [error, setError] = useState('')
    const [notice, setNotice] = useState('')
    const [cancelling, setCancelling] = useState<SignupInvitation | null>(null)

    const day = (iso: string) => format(new Date(iso), 'd MMM yyyy', { locale: dateLocale() })

    async function send(address: string) {
        setError('')
        setNotice('')
        setSending(true)
        try {
            const { data } = await api.post<SignupInvitation>('/admin/signup-invitations', { email: address })
            setInvitations((prev) => [data, ...prev.filter((i) => i.email !== data.email || i.status === 'USED')])
            const days = Math.round((Date.parse(data.expiresAt) - Date.parse(data.createdAt)) / 86_400_000)
            setNotice(t('admin.invitations.sent', { email: data.email, days }))
            setEmail('')
        } catch (err) {
            setError(apiErrorMessage(err, t('admin.invitations.sendFailed')))
        } finally {
            setSending(false)
        }
    }

    function submit(e: React.FormEvent) {
        e.preventDefault()
        if (email.trim()) void send(email.trim())
    }

    async function cancel(invitation: SignupInvitation) {
        setError('')
        setNotice('')
        try {
            await api.delete(`/admin/signup-invitations/${invitation.id}`)
            setInvitations((prev) => prev.filter((i) => i.id !== invitation.id))
        } catch (err) {
            setError(apiErrorMessage(err, t('admin.invitations.cancelFailed')))
        } finally {
            setCancelling(null)
        }
    }

    return (
        <div>
            {registration.mode && (
                <p
                    className={`text-sm rounded-xl border px-4 py-3 mb-5 ${
                        registration.mode === 'INVITATION'
                            ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                            : 'border-amber-200 bg-amber-50 text-amber-800'
                    }`}
                >
                    <Trans
                        i18nKey={
                            registration.mode === 'INVITATION'
                                ? 'admin.invitations.modeInvitation'
                                : 'admin.invitations.modeOpen'
                        }
                        components={{ strong: <strong />, code: <code className="font-mono text-xs" /> }}
                    />
                </p>
            )}

            <form onSubmit={submit} className="bg-surface border border-border rounded-xl p-4 mb-5">
                <label htmlFor="invite-email" className="block text-xs font-medium text-slate-600 mb-1.5">
                    {t('admin.invitations.emailLabel')}
                </label>
                <div className="flex flex-wrap gap-3">
                    <input
                        id="invite-email"
                        type="email"
                        value={email}
                        onChange={(e) => setEmail(e.target.value)}
                        placeholder={t('common.emailPlaceholder')}
                        maxLength={255}
                        required
                        className="flex-1 min-w-[200px] h-9 rounded-lg border border-border-strong bg-surface-muted px-3 text-sm text-slate-800 placeholder-slate-400 outline-none focus:border-brand-500 transition"
                    />
                    <button
                        type="submit"
                        disabled={sending || !email.trim()}
                        className="h-9 px-4 rounded-lg bg-brand-gradient hover:opacity-90 text-white text-sm font-medium transition disabled:opacity-60"
                    >
                        {sending ? t('admin.invitations.sending') : t('admin.invitations.send')}
                    </button>
                </div>
            </form>

            {notice && (
                <p role="status" className="text-xs text-emerald-700 bg-emerald-50 border border-emerald-100 rounded-lg px-3 py-2 mb-4">
                    {notice}
                </p>
            )}
            {error && (
                <p role="alert" className="text-xs text-red-500 bg-red-50 border border-red-100 rounded-lg px-3 py-2 mb-4">
                    {error}
                </p>
            )}
            {loadError && (
                <ErrorMessage onRetry={reload} className="mb-4">
                    {loadError}
                </ErrorMessage>
            )}

            {loading ? (
                <p className="text-sm text-slate-500">{t('common.loading')}</p>
            ) : invitations.length === 0 ? (
                <p className="text-sm text-slate-500">{t('admin.invitations.empty')}</p>
            ) : (
                <div className="bg-surface border border-border rounded-2xl overflow-hidden">
                    <div className="px-5 py-3 border-b border-border bg-surface-muted/60">
                        <span className="text-xs font-medium text-slate-600">
                            {t('admin.invitations.count', { count: invitations.length })}
                        </span>
                    </div>
                    <ul>
                        {invitations.map((invitation) => (
                            <li
                                key={invitation.id}
                                className="px-5 py-4 border-b border-border last:border-b-0 flex flex-wrap items-center gap-x-4 gap-y-2"
                            >
                                <div className="min-w-0 flex-1">
                                    <p className="text-sm font-medium text-slate-800 truncate">{invitation.email}</p>
                                    <p className="text-xs text-slate-400">
                                        {invitation.invitedBy
                                            ? t('admin.invitations.sentBy', {
                                                  date: day(invitation.createdAt),
                                                  name: invitation.invitedBy,
                                              })
                                            : t('admin.invitations.sentOn', { date: day(invitation.createdAt) })}
                                        {' · '}
                                        {invitation.status === 'USED' && invitation.usedAt
                                            ? invitation.username
                                                ? t('admin.invitations.usedBy', {
                                                      name: invitation.username,
                                                      date: day(invitation.usedAt),
                                                  })
                                                : t('admin.invitations.usedOn', { date: day(invitation.usedAt) })
                                            : t('admin.invitations.expires', { date: day(invitation.expiresAt) })}
                                    </p>
                                </div>

                                <span
                                    className={`shrink-0 w-24 text-center text-xs font-medium rounded-full px-2.5 py-1 border ${BADGE[invitation.status]}`}
                                >
                                    {t(`admin.invitations.${invitation.status.toLowerCase() as 'pending' | 'used' | 'expired'}`)}
                                </span>

                                <div className="flex items-center justify-end gap-2 shrink-0 w-[190px]">
                                    {invitation.status !== 'USED' && (
                                        <>
                                            <button
                                                onClick={() => void send(invitation.email)}
                                                disabled={sending}
                                                className="h-8 px-3 rounded-lg border border-blue-200 bg-blue-50 text-blue-700 hover:bg-blue-100 text-xs font-medium transition disabled:opacity-60"
                                            >
                                                {t('admin.invitations.resend')}
                                            </button>
                                            <button
                                                onClick={() => setCancelling(invitation)}
                                                aria-label={t('admin.invitations.cancelLabel', { email: invitation.email })}
                                                className="h-8 px-3 rounded-lg border border-red-200 bg-red-50 text-red-700 hover:bg-red-100 text-xs font-medium transition"
                                            >
                                                {t('admin.invitations.cancel')}
                                            </button>
                                        </>
                                    )}
                                </div>
                            </li>
                        ))}
                    </ul>
                </div>
            )}

            {cancelling && (
                <ConfirmDialog
                    title={t('admin.invitations.cancelTitle', { email: cancelling.email })}
                    body={
                        <Trans
                            i18nKey="admin.invitations.cancelBody"
                            values={{ email: cancelling.email }}
                            components={{ strong: <strong /> }}
                        />
                    }
                    confirmLabel={t('admin.invitations.cancelConfirm')}
                    icon="✉️"
                    onCancel={() => setCancelling(null)}
                    onConfirm={() => cancel(cancelling)}
                />
            )}
        </div>
    )
}
