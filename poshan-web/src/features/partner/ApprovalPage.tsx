import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useMarket } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Checkbox, Facts, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { OrganisationShell } from '@/components/work/OrganisationShell'
import { useAction } from '@/components/work/useAction'
import { DOCUMENT, VEHICLE, VERIFICATION_STATUS } from '@/components/work/words'
import { commonText } from '@/components/words/commonText'
import { keysOf } from '@/components/words/words'
import {
  documentTypeSchema,
  fetchPartnerTermsVersion,
  fetchVerifications,
  saveDetails,
  submitVerification,
  uploadDocument,
  vehicleSchema,
  type Verification,
  verificationsKey,
} from './api'
import { detailRows } from './detailRows'
import { Documents } from './Documents'
import { partnerTerms } from './terms'
import { text } from './text'

const words = text.approval

/** Where a partner gets approved: details, documents, and then the check by our staff. */
export function ApprovalPage() {
  return (
    <OrganisationShell ownerOnly>
      {({ id }) => (
        <>
          <h1 className="text-2xl font-semibold">{words.title}</h1>
          <Applications organisationId={id} />
        </>
      )}
    </OrganisationShell>
  )
}

function Applications({ organisationId }: { organisationId: string }) {
  const applications = useQuery({
    queryKey: verificationsKey(organisationId),
    queryFn: ({ signal }) => fetchVerifications(organisationId, signal),
  })
  return (
    <Loaded query={applications}>
      {(items) =>
        items.length === 0 ? (
          <p className="text-sm">
            {words.none} <TextLink to={`/work/${organisationId}/kitchens`}>{words.addKitchen}</TextLink>
          </p>
        ) : (
          items.map((item) => <Application key={item.id} application={item} />)
        )
      }
    </Loaded>
  )
}

function Application({ application }: { application: Verification }) {
  const { id, organisationId, organisationName, kitchenName, status, reason, missingDocuments } = application
  const open = status === 'DRAFT' || status === 'MORE_NEEDED'
  const name = kitchenName ?? organisationName
  return (
    <section aria-label={name} className={`${card} space-y-5`}>
      <div>
        <h2 className="text-lg font-semibold">{name}</h2>
        <p className="text-sm font-medium">{VERIFICATION_STATUS[status]}</p>
        {reason ? (
          <p className="mt-1 text-sm">
            <span className="text-muted">{words.reason}: </span>
            <span>{reason}</span>
          </p>
        ) : null}
      </div>
      {missingDocuments.length > 0 ? (
        <div className="text-sm">
          <h3 className="font-medium">{words.missing}</h3>
          <ul aria-label={words.missing} className="list-disc pl-5">
            {missingDocuments.map((type) => (
              <li key={type}>{DOCUMENT[type]}</li>
            ))}
          </ul>
        </div>
      ) : null}
      {application.legalName ? <Facts rows={detailRows(application)} /> : null}
      {open ? <DetailsForm application={application} /> : null}
      <div className="space-y-3">
        <h3 className="font-medium">{words.documents}</h3>
        <Documents verification={application} />
        {status === 'REJECTED' ? null : <UploadForm verificationId={id} organisationId={organisationId} />}
      </div>
      {open && application.legalName ? <Submit verificationId={id} organisationId={organisationId} /> : null}
    </section>
  )
}

const capitalised = (words: string) => words.charAt(0).toUpperCase() + words.slice(1)

function DetailsForm({ application }: { application: Verification }) {
  const { id, organisationId, type } = application
  const market = useMarket(application.market)
  const { partnerTaxNumber: taxNumber, partnerSalesTaxNumber: salesTaxNumber } = market
  const hasIban = market.bankAccount === 'IBAN'
  const foodLicence = type === 'KITCHEN' ? market.foodLicence : null
  const [differs, setDiffers] = useState(false)
  const [vehicle, setVehicle] = useState(application.vehicle ?? 'BICYCLE')
  const [insulated, setInsulated] = useState(application.insulatedTransport)
  const [values, setValues] = useState({
    legalName: application.legalName ?? '',
    taxNumber: application.taxNumber ?? '',
    salesTaxNumber: application.salesTaxNumber ?? '',
    iban: '',
    accountNumber: '',
    accountAgain: '',
    bankCode: '',
    foodLicence: application.foodLicence ?? '',
    publicTitle: application.publicTitle ?? '',
    qualification: application.qualification ?? '',
    issuer: application.issuer ?? '',
  })
  const save = useAction((body: Parameters<typeof saveDetails>[1]) => saveDetails(id, body), [
    verificationsKey(organisationId),
  ])
  const field = (key: keyof typeof values, maxLength: number) => ({
    id: `${id}-${key}`,
    label: words[key],
    required: true,
    maxLength,
    value: values[key],
    onChange: (event: { target: { value: string } }) => setValues({ ...values, [key]: event.target.value }),
  })
  const nutritionist = type === 'NUTRITIONIST'
  const courier = type === 'DELIVERY'

  function submit(event: FormEvent) {
    event.preventDefault()
    const isTypo = !hasIban && values.accountNumber.trim() !== values.accountAgain.trim()
    setDiffers(isTypo)
    if (isTypo) {
      return
    }
    save.mutate({
      legalName: values.legalName.trim(),
      taxNumber: values.taxNumber.trim(),
      salesTaxNumber: salesTaxNumber ? values.salesTaxNumber.trim() || null : null,
      iban: hasIban ? values.iban.trim() : null,
      accountNumber: hasIban ? null : values.accountNumber.trim(),
      bankCode: hasIban ? null : values.bankCode.trim(),
      foodLicence: foodLicence ? values.foodLicence.trim() : null,
      publicTitle: nutritionist ? values.publicTitle.trim() : null,
      qualification: nutritionist ? values.qualification.trim() : null,
      issuer: nutritionist ? values.issuer.trim() : null,
      vehicle: courier ? vehicle : null,
      insulatedTransport: courier && insulated,
    })
  }

  return (
    <form onSubmit={submit} aria-label={words.details} className="max-w-xl space-y-3">
      <h3 className="font-medium">{words.details}</h3>
      <Field {...field('legalName', 150)} />
      <Field {...field('taxNumber', 40)} label={capitalised(taxNumber.name)} hint={taxNumber.looks ? capitalised(taxNumber.looks) : undefined} />
      {salesTaxNumber ? (
        <Field
          {...field('salesTaxNumber', 30)}
          label={salesTaxNumber.name}
          required={false}
          hint={words.ifRegistered(capitalised(salesTaxNumber.looks ?? ''))}
        />
      ) : null}
      {foodLicence ? (
        <Field {...field('foodLicence', 30)} label={foodLicence.name} hint={foodLicence.looks} inputMode="numeric" />
      ) : null}
      {hasIban ? (
        <Field {...field('iban', 42)} hint={words.ibanHint} autoComplete="off" />
      ) : (
        <>
          <Field {...field('accountNumber', 30)} hint={words.accountHint} inputMode="numeric" autoComplete="off" />
          {/* Unlike an IBAN, an account number has no check digits that would find a typing error. */}
          <Field
            {...field('accountAgain', 30)}
            inputMode="numeric"
            autoComplete="off"
            error={differs ? words.accountsDiffer : undefined}
          />
          <Field {...field('bankCode', 20)} hint={words.bankCodeHint} autoComplete="off" />
        </>
      )}
      {nutritionist ? (
        <>
          <Field {...field('publicTitle', 100)} />
          <Field {...field('qualification', 150)} />
          <Field {...field('issuer', 150)} />
        </>
      ) : null}
      {courier ? (
        <>
          <SelectField
            label={words.vehicle}
            value={vehicle}
            onChange={(event) => setVehicle(vehicleSchema.parse(event.target.value))}
            options={keysOf(VEHICLE).map((key) => [key, VEHICLE[key]])}
          />
          <Checkbox label={words.insulated} checked={insulated} onChange={(event) => setInsulated(event.target.checked)} />
        </>
      ) : null}
      <Failure of={save} />
      <Button type="submit" variant="outline" disabled={save.isPending}>
        {words.saveDetails}
      </Button>
    </form>
  )
}

function UploadForm({ verificationId, organisationId }: { verificationId: string; organisationId: string }) {
  const [type, setType] = useState<keyof typeof DOCUMENT>('INSURANCE')
  const [issuedOn, setIssuedOn] = useState('')
  const [expiresOn, setExpiresOn] = useState('')
  const [file, setFile] = useState<File>()
  // A file field can only be emptied by making a new one.
  const [round, setRound] = useState(0)
  const upload = useAction(
    (document: Parameters<typeof uploadDocument>[1]) => uploadDocument(verificationId, document),
    [verificationsKey(organisationId)],
    () => {
      setFile(undefined)
      setIssuedOn('')
      setExpiresOn('')
      setRound(round + 1)
    },
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    if (file) {
      upload.mutate({ type, issuedOn, expiresOn, file })
    }
  }

  return (
    <form onSubmit={submit} aria-label={words.upload} className="max-w-xl space-y-3">
      <SelectField
        id={`${verificationId}-kind`}
        label={words.kind}
        value={type}
        onChange={(event) => setType(documentTypeSchema.parse(event.target.value))}
        options={keysOf(DOCUMENT).map((key) => [key, DOCUMENT[key]])}
      />
      <div className="grid gap-3 sm:grid-cols-2">
        <Field
          id={`${verificationId}-issued`}
          label={words.issuedOn}
          type="date"
          required
          value={issuedOn}
          onChange={(event) => setIssuedOn(event.target.value)}
        />
        <Field
          id={`${verificationId}-expires`}
          label={words.expiresOn}
          type="date"
          value={expiresOn}
          onChange={(event) => setExpiresOn(event.target.value)}
        />
      </div>
      <Field
        key={round}
        id={`${verificationId}-file`}
        label={words.file}
        type="file"
        accept="application/pdf,image/jpeg,image/png"
        hint={words.fileHint}
        className="py-2"
        onChange={(event) => setFile(event.target.files?.[0])}
      />
      <Failure of={upload} />
      <Button type="submit" variant="outline" disabled={!file || upload.isPending}>
        {words.upload}
      </Button>
    </form>
  )
}

function Submit({ verificationId, organisationId }: { verificationId: string; organisationId: string }) {
  const version = useQuery({
    queryKey: ['partner-terms-version'],
    queryFn: ({ signal }) => fetchPartnerTermsVersion(signal),
  })
  const [accepted, setAccepted] = useState(false)
  const submit = useAction((terms: string) => submitVerification(verificationId, terms), [
    verificationsKey(organisationId),
  ])
  return (
    <Loaded query={version}>
      {(current) => {
        const terms = partnerTerms(current)
        return terms ? (
          <div className="space-y-3">
            <h3 className="font-medium">{words.terms}</h3>
            <div className="space-y-1 text-sm text-muted">
              {terms.map((paragraph) => (
                <p key={paragraph}>{paragraph}</p>
              ))}
            </div>
            <Checkbox label={words.accept} checked={accepted} onChange={(event) => setAccepted(event.target.checked)} />
            <Failure of={submit} />
            <Button disabled={!accepted || submit.isPending} onClick={() => submit.mutate(current)}>
              {words.submit}
            </Button>
          </div>
        ) : (
          <Notice tone="danger">
            <p className="font-medium">{commonText.outdated}</p>
            <p>{commonText.outdatedHint}</p>
          </Notice>
        )
      }}
    </Loaded>
  )
}
