import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Link } from 'react-router'
import { categoryOptions, subtreeIds } from '@/components/recipes/categoryTree'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { StatusMessage } from '@/components/ui/status-message'
import type { Category } from '@/services/api/catalogue'
import { createCategory, deleteCategory, listCategories, updateCategory } from './api'

const selectClass = 'h-10 rounded-md border border-border bg-surface px-3 text-sm'
const indent = (depth: number) => '  '.repeat(depth)

/** The category tree: add, rename, move and delete. Recipes are put in categories on their own review page. */
export function OperatorCategoriesPage() {
  const queryClient = useQueryClient()
  const key = ['operator', 'categories'] as const
  const categories = useQuery({ queryKey: key, queryFn: ({ signal }) => listCategories(signal) })
  const [editing, setEditing] = useState<string | null>(null)
  const done = (tree: Category[]) => {
    queryClient.setQueryData(key, tree)
    void queryClient.invalidateQueries({ queryKey: ['categories'] })
    setEditing(null)
  }
  const add = useMutation({
    mutationFn: (v: { name: string; parentId: string | null }) => createCategory(v.name, v.parentId),
    onSuccess: done,
  })
  const save = useMutation({
    mutationFn: (v: { id: string; name: string; parentId: string | null }) => updateCategory(v.id, v.name, v.parentId),
    onSuccess: done,
  })
  const remove = useMutation({ mutationFn: deleteCategory, onSuccess: done })
  const failure = add.error ?? save.error ?? remove.error

  return (
    <SignedInShell>
      <div className="space-y-6">
        <Link to="/operator/catalogue" className="text-sm text-primary underline-offset-4 hover:underline">
          ← Catalogue
        </Link>
        <h1 className="text-2xl font-semibold">Categories</h1>
        <p className="text-sm text-muted">
          Families browse recipes by these. A recipe can sit in several categories, and a category includes everything under it.
          Changes apply at once; a category can only be deleted when it is empty.
        </p>
        {failure ? (
          <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
            {failure.message}
          </p>
        ) : null}

        {categories.isPending ? (
          <StatusMessage title="Loading…">Getting the categories.</StatusMessage>
        ) : categories.isError ? (
          <StatusMessage title="We could not load the categories" tone="danger" role="alert">
            {categories.error.message}
          </StatusMessage>
        ) : (
          <>
            <AddForm categories={categories.data} busy={add.isPending} onAdd={(name, parentId) => add.mutate({ name, parentId })} />
            {categories.data.length === 0 ? (
              <p className="text-sm text-muted">No categories yet.</p>
            ) : (
              <ul className="divide-y divide-border rounded-xl border border-border bg-surface">
                {categoryOptions(categories.data).map((category) => (
                  <li key={category.id} className="p-3 text-sm">
                    {editing === category.id ? (
                      <EditForm
                        category={category}
                        categories={categories.data}
                        busy={save.isPending}
                        onSave={(name, parentId) => save.mutate({ id: category.id, name, parentId })}
                        onCancel={() => setEditing(null)}
                      />
                    ) : (
                      <div className="flex items-center justify-between gap-3">
                        <span>
                          {indent(category.depth)}
                          <span className="font-medium">{category.name}</span>{' '}
                          <span className="text-muted">
                            ({category.recipeCount} {category.recipeCount === 1 ? 'recipe' : 'recipes'})
                          </span>
                        </span>
                        <span className="flex gap-2">
                          <Button variant="outline" onClick={() => setEditing(category.id)} aria-label={`Edit ${category.name}`}>
                            Edit
                          </Button>
                          <Button
                            variant="outline"
                            disabled={remove.isPending}
                            onClick={() => remove.mutate(category.id)}
                            aria-label={`Delete ${category.name}`}
                          >
                            Delete
                          </Button>
                        </span>
                      </div>
                    )}
                  </li>
                ))}
              </ul>
            )}
          </>
        )}
      </div>
    </SignedInShell>
  )
}

type ParentSelectProps = {
  id: string
  categories: Category[]
  value: string
  onChange: (value: string) => void
  exclude?: Set<string>
}

function ParentSelect({ id, categories, value, onChange, exclude }: ParentSelectProps) {
  return (
    <div className="space-y-1">
      <label htmlFor={id} className="text-sm font-medium">
        Under
      </label>
      <select id={id} className={selectClass} value={value} onChange={(e) => onChange(e.target.value)}>
        <option value="">Top level</option>
        {categoryOptions(categories)
          .filter((option) => !exclude?.has(option.id))
          .map((option) => (
            <option key={option.id} value={option.id}>
              {indent(option.depth)}
              {option.name}
            </option>
          ))}
      </select>
    </div>
  )
}

type AddFormProps = { categories: Category[]; busy: boolean; onAdd: (name: string, parentId: string | null) => void }

function AddForm({ categories, busy, onAdd }: AddFormProps) {
  const [name, setName] = useState('')
  const [parentId, setParentId] = useState('')
  const submit = (event: FormEvent) => {
    event.preventDefault()
    if (name.trim()) {
      onAdd(name.trim(), parentId || null)
      setName('')
    }
  }
  return (
    <form onSubmit={submit} aria-label="Add a category" className="flex flex-wrap items-end gap-3">
      <Field label="New category" value={name} maxLength={80} onChange={(e) => setName(e.target.value)} className="w-56" />
      <ParentSelect id="new-category-parent" categories={categories} value={parentId} onChange={setParentId} />
      <Button type="submit" disabled={busy || !name.trim()}>
        Add
      </Button>
    </form>
  )
}

type EditFormProps = {
  category: Category
  categories: Category[]
  busy: boolean
  onSave: (name: string, parentId: string | null) => void
  onCancel: () => void
}

function EditForm({ category, categories, busy, onSave, onCancel }: EditFormProps) {
  const [name, setName] = useState(category.name)
  const [parentId, setParentId] = useState(category.parentId ?? '')
  return (
    <form
      aria-label={`Edit ${category.name}`}
      className="flex flex-wrap items-end gap-3"
      onSubmit={(event) => {
        event.preventDefault()
        if (name.trim()) onSave(name.trim(), parentId || null)
      }}
    >
      <Field label="Name" value={name} maxLength={80} onChange={(e) => setName(e.target.value)} className="w-56" />
      <ParentSelect
        id={`parent-${category.id}`}
        categories={categories}
        value={parentId}
        onChange={setParentId}
        exclude={subtreeIds(categories, category.id)}
      />
      <Button type="submit" disabled={busy || !name.trim()}>
        Save
      </Button>
      <Button variant="outline" onClick={onCancel}>
        Cancel
      </Button>
    </form>
  )
}
