import type { ComponentProps } from 'react'
import { Checkbox, TextLink } from '@/components/ui/parts'
import type { Market } from '@/services/api/markets'
import { legalWords as words } from './words'

type AcceptTermsProps = Omit<ComponentProps<typeof Checkbox>, 'label'> & { market: Market }

/** The tick box for the terms of a country, never ticked beforehand, with both texts one click away. */
export const AcceptTerms = ({ market, ...box }: AcceptTermsProps) => (
  <div>
    <Checkbox label={words.accept(market.name)} {...box} />
    <div className="ml-6 flex flex-wrap gap-x-4 gap-y-1 text-sm">
      <TextLink to={`/terms?country=${market.code}`} target="_blank">
        {words.readTerms}
      </TextLink>
      <TextLink to={`/privacy?country=${market.code}`} target="_blank">
        {words.readPrivacy}
      </TextLink>
    </div>
  </div>
)
