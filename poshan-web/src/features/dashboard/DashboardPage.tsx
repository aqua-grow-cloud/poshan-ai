import { Link } from "react-router";
import { SignedInShell } from "@/components/layout/SignedInShell";
import { useSession } from "@/features/authentication";
import { useMyFamily } from "@/components/families/useMyFamily";
import { NextMeal } from "./NextMeal";

export function DashboardPage() {
  const state = useSession();
  if (state.status !== "signed-in") {
    return null;
  }
  const { session } = state;
  const isOperator = session.roles.includes("PLATFORM_OPERATOR");

  return (
    <SignedInShell>
      <section className="space-y-6">
        <div className="space-y-1">
          <h1 className="text-2xl font-semibold">
            Hello, {session.displayName ?? session.email ?? "there"}
          </h1>
          <p className="text-sm text-muted">
            You are signed in{isOperator ? " as platform operator" : ""}. This
            is private to you.
          </p>
        </div>
        {isOperator ? <OperatorCard /> : <FamilyCard />}
        {isOperator ? null : <NextMeal />}
        <div className="grid gap-3 sm:grid-cols-2">
          <PlanCard />
          <RecipesCard />
          <ProfileCard />
        </div>
      </section>
    </SignedInShell>
  );
}

const cardClass = "block rounded-xl border border-border bg-surface p-6";

function OperatorCard() {
  return (
    <div className="grid gap-3 sm:grid-cols-2">
      <Link to="/operator" className={`${cardClass} hover:bg-background`}>
        <p className="font-medium">Families</p>
        <p className="mt-1 text-sm text-muted">
          Create families and give their admins a join link.
        </p>
      </Link>
      <Link
        to="/operator/catalogue"
        className={`${cardClass} hover:bg-background`}
      >
        <p className="font-medium">Catalogue</p>
        <p className="mt-1 text-sm text-muted">
          Import recipes and ingredients, then review and publish them.
        </p>
      </Link>
    </div>
  );
}

function PlanCard() {
  return (
    <Link to="/plan" className={`${cardClass} hover:bg-background`}>
      <p className="font-medium">Meal plan</p>
      <p className="mt-1 text-sm text-muted">
        Plan your week from published recipes.
      </p>
    </Link>
  );
}

function ProfileCard() {
  return (
    <Link to="/account/food" className={`${cardClass} hover:bg-background`}>
      <p className="font-medium">Food preferences</p>
      <p className="mt-1 text-sm text-muted">
        Your diet, cuisines and ingredients to avoid. Private to you.
      </p>
    </Link>
  );
}

function RecipesCard() {
  return (
    <Link to="/recipes" className={`${cardClass} hover:bg-background`}>
      <p className="font-medium">Recipes</p>
      <p className="mt-1 text-sm text-muted">
        Browse published recipes with their nutrition.
      </p>
    </Link>
  );
}

function FamilyCard() {
  const family = useMyFamily();

  if (family.isPending) {
    return <p className="text-sm text-muted">Loading your family…</p>;
  }
  if (family.isError) {
    return (
      <p role="alert" className="text-sm text-danger">
        We could not load your family.
      </p>
    );
  }
  if (family.data === null) {
    return (
      <div className={`${cardClass} border-dashed text-center`}>
        <p className="font-medium">You are not in a family yet</p>
        <p className="mt-1 text-sm text-muted">
          Ask your family admin for a join link, then open it.
        </p>
      </div>
    );
  }
  return (
    <Link to="/account/family" className={`${cardClass} hover:bg-background`}>
      <p className="font-medium">{family.data.name}</p>
      <p className="mt-1 text-sm text-muted">
        {family.data.role === "FAMILY_ADMIN"
          ? "Manage members and join links."
          : "You are a member of this family."}
      </p>
    </Link>
  );
}
