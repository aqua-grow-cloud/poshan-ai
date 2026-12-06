import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Link } from 'react-router'
import { categoryOptions } from '@/components/recipes/categoryTree'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { StatusMessage } from '@/components/ui/status-message'
import { fetchAttributeClasses } from '@/features/recipes/api'
import type { Attribute, AttributeClass, AttributeKind, Category } from '@/services/api/catalogue'
import {
  createAttribute,
  createAttributeClass,
  deleteAttribute,
  deleteAttributeClass,
  listCategories,
  updateAttribute,
  updateAttributeClass,
} from './api'

const selectClass = 'h-10 rounded-md border border-border bg-surface px-3 text-sm'
const KINDS: { value: AttributeKind; label: string }[] = [
  { value: 'SINGLE', label: 'One choice' },
  { value: 'MULTI', label: 'Several choices' },
  { value: 'YES_NO', label: 'Yes or no' },
]

/** Attribute classes, their attributes and values: what recipes in the chosen categories can be described by. */
export function OperatorAttributesPage() {
  const queryClient = useQueryClient()
  const classes = useQuery({ queryKey: ['attribute-classes'], queryFn: ({ signal }) => fetchAttributeClasses(signal) })
  const categories = useQuery({ queryKey: ['operator', 'categories'], queryFn: ({ signal }) => listCategories(signal) })
  const [editing, setEditing] = useState<string | null>(null)
  const done = (tree: AttributeClass[]) => {
    queryClient.setQueryData(['attribute-classes'], tree)
    setEditing(null)
  }
  const addClass = useMutation({ mutationFn: (v: { name: string; categoryIds: string[] }) => createAttributeClass(v.name, v.categoryIds), onSuccess: done })
  const saveClass = useMutation({
    mutationFn: (v: { id: string; name: string; categoryIds: string[] }) => updateAttributeClass(v.id, v.name, v.categoryIds),
    onSuccess: done,
  })
  const removeClass = useMutation({ mutationFn: deleteAttributeClass, onSuccess: done })
  const addAttribute = useMutation({
    mutationFn: (v: { classId: string; name: string; kind: AttributeKind; labels: string[] }) => createAttribute(v.classId, v.name, v.kind, v.labels),
    onSuccess: done,
  })
  const saveAttribute = useMutation({
    mutationFn: (v: { id: string; name: string; options: { id?: string; label: string }[] }) => updateAttribute(v.id, v.name, v.options),
    onSuccess: done,
  })
  const removeAttribute = useMutation({ mutationFn: deleteAttribute, onSuccess: done })
  const failure = [addClass, saveClass, removeClass, addAttribute, saveAttribute, removeAttribute].find((m) => m.error)?.error

  return (
    <SignedInShell>
      <div className="space-y-6">
        <Link to="/operator/catalogue" className="text-sm text-primary underline-offset-4 hover:underline">
          ← Catalogue
        </Link>
        <h1 className="text-2xl font-semibold">Attributes</h1>
        <p className="text-sm text-muted">
          A class is attached to categories and holds the attributes that recipes in them (and below them) can be described by,
          such as Fibre: low, medium, high. Families can filter recipes by these values. Changes apply at once.
        </p>
        {failure ? (
          <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
            {failure.message}
          </p>
        ) : null}

        {classes.isPending || categories.isPending ? (
          <StatusMessage title="Loading…">Getting the attributes.</StatusMessage>
        ) : classes.isError || categories.isError ? (
          <StatusMessage title="We could not load the attributes" tone="danger" role="alert">
            {(classes.error ?? categories.error)?.message}
          </StatusMessage>
        ) : (
          <>
            <ClassForm
              label="Add a class"
              submitLabel="Add class"
              categories={categories.data}
              busy={addClass.isPending}
              onSubmit={(name, categoryIds) => addClass.mutate({ name, categoryIds })}
            />
            {classes.data.length === 0 ? <p className="text-sm text-muted">No attribute classes yet.</p> : null}
            {classes.data.map((attributeClass) => (
              <section key={attributeClass.id} aria-label={attributeClass.name} className="space-y-3 rounded-xl border border-border bg-surface p-4">
                {editing === attributeClass.id ? (
                  <ClassForm
                    label={`Edit ${attributeClass.name}`}
                    submitLabel="Save"
                    initial={attributeClass}
                    categories={categories.data}
                    busy={saveClass.isPending}
                    onSubmit={(name, categoryIds) => saveClass.mutate({ id: attributeClass.id, name, categoryIds })}
                    onCancel={() => setEditing(null)}
                  />
                ) : (
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div>
                      <h2 className="text-lg font-semibold">{attributeClass.name}</h2>
                      <p className="text-xs text-muted">
                        {attributeClass.categoryIds.length === 0
                          ? 'Not attached to any category yet.'
                          : `Applies to: ${categoryNames(categories.data, attributeClass.categoryIds)}`}
                      </p>
                    </div>
                    <span className="flex gap-2">
                      <Button variant="outline" onClick={() => setEditing(attributeClass.id)} aria-label={`Edit ${attributeClass.name}`}>
                        Edit
                      </Button>
                      <Button variant="outline" disabled={removeClass.isPending} onClick={() => removeClass.mutate(attributeClass.id)} aria-label={`Delete ${attributeClass.name}`}>
                        Delete
                      </Button>
                    </span>
                  </div>
                )}
                <ul className="divide-y divide-border">
                  {attributeClass.attributes.map((attribute) => (
                    <li key={attribute.id} className="py-2 text-sm">
                      {editing === attribute.id ? (
                        <AttributeForm
                          attribute={attribute}
                          busy={saveAttribute.isPending}
                          onSave={(name, options) => saveAttribute.mutate({ id: attribute.id, name, options })}
                          onCancel={() => setEditing(null)}
                        />
                      ) : (
                        <div className="flex flex-wrap items-center justify-between gap-3">
                          <span>
                            <span className="font-medium">{attribute.name}</span>{' '}
                            <span className="text-muted">
                              ({KINDS.find((kind) => kind.value === attribute.kind)?.label.toLowerCase()}): {attribute.options.map((option) => option.label).join(', ')}
                            </span>
                          </span>
                          <span className="flex gap-2">
                            <Button variant="outline" onClick={() => setEditing(attribute.id)} aria-label={`Edit attribute ${attribute.name}`}>
                              Edit
                            </Button>
                            <Button variant="outline" disabled={removeAttribute.isPending} onClick={() => removeAttribute.mutate(attribute.id)} aria-label={`Delete attribute ${attribute.name}`}>
                              Delete
                            </Button>
                          </span>
                        </div>
                      )}
                    </li>
                  ))}
                </ul>
                <NewAttributeForm
                  className={attributeClass.name}
                  busy={addAttribute.isPending}
                  onAdd={(name, kind, labels) => addAttribute.mutate({ classId: attributeClass.id, name, kind, labels })}
                />
              </section>
            ))}
          </>
        )}
      </div>
    </SignedInShell>
  )
}

const categoryNames = (categories: Category[], ids: string[]) =>
  categories
    .filter((category) => ids.includes(category.id))
    .map((category) => category.name)
    .join(', ')

type ClassFormProps = {
  label: string
  submitLabel: string
  categories: Category[]
  busy: boolean
  initial?: AttributeClass
  onSubmit: (name: string, categoryIds: string[]) => void
  onCancel?: () => void
}

function ClassForm({ label, submitLabel, categories, busy, initial, onSubmit, onCancel }: ClassFormProps) {
  const [name, setName] = useState(initial?.name ?? '')
  const [chosen, setChosen] = useState<Set<string>>(new Set(initial?.categoryIds ?? []))
  const toggle = (id: string) =>
    setChosen((current) => {
      const next = new Set(current)
      if (!next.delete(id)) next.add(id)
      return next
    })
  const submit = (event: FormEvent) => {
    event.preventDefault()
    if (!name.trim()) return
    onSubmit(name.trim(), [...chosen])
    if (!initial) {
      setName('')
      setChosen(new Set())
    }
  }
  return (
    <form onSubmit={submit} aria-label={label} className="space-y-3">
      <Field label={initial ? 'Name' : 'New class'} value={name} maxLength={80} onChange={(e) => setName(e.target.value)} className="w-64" />
      <fieldset className="space-y-1">
        <legend className="text-sm font-medium">Applies to recipes in</legend>
        {categoryOptions(categories).map((category) => (
          <label key={category.id} className="flex items-center gap-2 text-sm" style={{ paddingLeft: `${category.depth * 1.25}rem` }}>
            <input type="checkbox" checked={chosen.has(category.id)} onChange={() => toggle(category.id)} />
            {category.name}
          </label>
        ))}
      </fieldset>
      <div className="flex gap-2">
        <Button type="submit" disabled={busy || !name.trim()}>
          {submitLabel}
        </Button>
        {onCancel ? (
          <Button variant="outline" onClick={onCancel}>
            Cancel
          </Button>
        ) : null}
      </div>
    </form>
  )
}

type NewAttributeFormProps = { className: string; busy: boolean; onAdd: (name: string, kind: AttributeKind, labels: string[]) => void }

function NewAttributeForm({ className, busy, onAdd }: NewAttributeFormProps) {
  const [name, setName] = useState('')
  const [kind, setKind] = useState<AttributeKind>('SINGLE')
  const [values, setValues] = useState('')
  const labels = values.split(',').map((value) => value.trim()).filter(Boolean)
  const ready = name.trim() !== '' && (kind === 'YES_NO' || labels.length > 0)
  return (
    <form
      aria-label={`Add an attribute to ${className}`}
      className="flex flex-wrap items-end gap-3"
      onSubmit={(event) => {
        event.preventDefault()
        if (!ready) return
        onAdd(name.trim(), kind, kind === 'YES_NO' ? [] : labels)
        setName('')
        setValues('')
      }}
    >
      <Field label="New attribute" value={name} maxLength={80} onChange={(e) => setName(e.target.value)} className="w-48" />
      <div className="space-y-1">
        <label htmlFor={`kind-${className}`} className="text-sm font-medium">
          Kind
        </label>
        <select id={`kind-${className}`} className={selectClass} value={kind} onChange={(e) => setKind(e.target.value as AttributeKind)}>
          {KINDS.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </select>
      </div>
      {kind === 'YES_NO' ? null : (
        <Field label="Values (comma separated)" value={values} onChange={(e) => setValues(e.target.value)} className="w-64" />
      )}
      <Button type="submit" disabled={busy || !ready}>
        Add attribute
      </Button>
    </form>
  )
}

type AttributeFormProps = {
  attribute: Attribute
  busy: boolean
  onSave: (name: string, options: { id?: string; label: string }[]) => void
  onCancel: () => void
}

/** Values keep their identity: a renamed row is the same value, a new row is new, a removed row goes (if no recipe has it). */
function AttributeForm({ attribute, busy, onSave, onCancel }: AttributeFormProps) {
  const [name, setName] = useState(attribute.name)
  const [rows, setRows] = useState<{ id?: string; label: string }[]>(attribute.options.map((option) => ({ id: option.id, label: option.label })))
  const fixed = attribute.kind === 'YES_NO'
  return (
    <form
      aria-label={`Edit attribute ${attribute.name}`}
      className="space-y-3"
      onSubmit={(event) => {
        event.preventDefault()
        if (name.trim()) onSave(name.trim(), rows.filter((row) => row.label.trim()).map((row) => ({ ...row, label: row.label.trim() })))
      }}
    >
      <Field label="Name" value={name} maxLength={80} onChange={(e) => setName(e.target.value)} className="w-64" />
      {fixed ? (
        <p className="text-sm text-muted">A yes or no attribute always has Yes and No.</p>
      ) : (
        <div className="space-y-2">
          {rows.map((row, index) => (
            <div key={row.id ?? `new-${index}`} className="flex items-end gap-2">
              <Field
                label={`Value ${index + 1}`}
                value={row.label}
                maxLength={80}
                onChange={(e) => setRows((current) => current.map((other, i) => (i === index ? { ...other, label: e.target.value } : other)))}
                className="w-48"
              />
              <Button variant="outline" onClick={() => setRows((current) => current.filter((_, i) => i !== index))} aria-label={`Remove value ${index + 1}`}>
                Remove
              </Button>
            </div>
          ))}
          <Button variant="outline" onClick={() => setRows((current) => [...current, { label: '' }])}>
            Add value
          </Button>
        </div>
      )}
      <div className="flex gap-2">
        <Button type="submit" disabled={busy || !name.trim()}>
          Save
        </Button>
        <Button variant="outline" onClick={onCancel}>
          Cancel
        </Button>
      </div>
    </form>
  )
}
