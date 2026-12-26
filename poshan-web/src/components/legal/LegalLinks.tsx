import { TextLink } from '@/components/ui/parts'
import { legalWords as words } from './words'

/** Stands below every page: who we are has to be easy to find from everywhere. */
export const LegalLinks = () => (
  <nav aria-label={words.label} className="flex flex-wrap gap-x-4 gap-y-1 print:hidden">
    <TextLink to="/company">{words.company}</TextLink>
    <TextLink to="/terms">{words.terms}</TextLink>
    <TextLink to="/privacy">{words.privacy}</TextLink>
  </nav>
)
