import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Link } from "react-router";
import { useMyFamily } from "@/components/families/useMyFamily";
import { Button } from "@/components/ui/button";
import { fetchRecommendations, setEntry } from "@/features/plan/api";
import { formatDay, todayInBerlin, addDays } from "@/features/plan/dates";
import { SLOTS } from "@/features/plan/slots";
import type { Recommendation } from "@/services/api/mealplan";

const SHOWN = 3;

/** "What should I eat next?": picks for the next free slot that fit the person's preferences. Only for people in a family. */
export function NextMeal() {
  const family = useMyFamily();
  if (!family.data) {
    return null;
  }
  return <Suggestions />;
}

function whenLabel(date: string): string {
  const today = todayInBerlin();
  if (date === today) return "today";
  if (date === addDays(today, 1)) return "tomorrow";
  return formatDay(date);
}

function Suggestions() {
  const queryClient = useQueryClient();
  const recommendation = useQuery({
    queryKey: ["recommendations"],
    queryFn: ({ signal }) => fetchRecommendations(signal),
    retry: false,
  });
  const [page, setPage] = useState(0);
  const [added, setAdded] = useState<Set<string>>(new Set());
  const add = useMutation({
    mutationFn: (variables: {
      date: string;
      slot: Recommendation["slot"];
      recipeId: string;
    }) => setEntry(variables.date, variables.slot, variables.recipeId),
    onSuccess: (_plan, variables) => {
      setAdded((current) => new Set(current).add(variables.recipeId));
      return queryClient.invalidateQueries({ queryKey: ["plan"] });
    },
  });

  return (
    <section aria-labelledby="next-meal" className="space-y-3">
      <h2 id="next-meal" className="text-lg font-semibold">
        What should I eat next?
      </h2>
      {recommendation.isPending ? (
        <p className="text-sm text-muted">Finding something for you…</p>
      ) : recommendation.isError ? (
        <p role="alert" className="text-sm text-danger">
          We could not load suggestions.
        </p>
      ) : (
        <Picks
          recommendation={recommendation.data}
          page={page}
          onNextPage={() => setPage((current) => current + 1)}
          added={added}
          adding={add.isPending}
          addFailed={add.isError}
          onAdd={(recipeId) =>
            add.mutate({
              date: recommendation.data.date,
              slot: recommendation.data.slot,
              recipeId,
            })
          }
        />
      )}
    </section>
  );
}

function Picks(props: {
  recommendation: Recommendation;
  page: number;
  onNextPage: () => void;
  added: Set<string>;
  adding: boolean;
  addFailed: boolean;
  onAdd: (recipeId: string) => void;
}) {
  const { recommendation, page, added } = props;
  const { picks } = recommendation;
  const slotLabel =
    SLOTS.find((entry) => entry.slot === recommendation.slot)?.label ??
    recommendation.slot;
  const where = `${slotLabel.toLowerCase()} ${whenLabel(recommendation.date)}`;

  if (picks.length === 0) {
    return (
      <p className="rounded-xl border border-dashed border-border p-4 text-sm text-muted">
        No recipes fit your preferences yet.{" "}
        <Link to="/account/food" className="underline underline-offset-4">
          Change your food preferences
        </Link>
      </p>
    );
  }

  const pages = Math.ceil(picks.length / SHOWN);
  const start = (page % pages) * SHOWN;
  const shown = picks.slice(start, start + SHOWN);

  return (
    <>
      <p className="text-sm text-muted">
        For {where}.
        {recommendation.slotFilled
          ? " You already planned this slot; adding replaces it."
          : ""}
      </p>
      <ul className="grid gap-3 sm:grid-cols-3">
        {shown.map(({ recipe, reasons }) => (
          <li
            key={recipe.id}
            className="flex flex-col justify-between gap-3 rounded-xl border border-border bg-surface p-4"
          >
            <div className="space-y-1">
              <Link
                to={`/recipes/${recipe.id}`}
                className="font-medium underline-offset-4 hover:underline"
              >
                {recipe.name}
              </Link>
              <p className="text-xs text-muted">{reasons.join(" · ")}</p>
            </div>
            {added.has(recipe.id) ? (
              <p role="status" className="text-sm font-medium">
                Added to {where}
              </p>
            ) : (
              <Button
                type="button"
                disabled={props.adding}
                onClick={() => props.onAdd(recipe.id)}
              >
                Add to {where}
              </Button>
            )}
          </li>
        ))}
      </ul>
      {props.addFailed ? (
        <p role="alert" className="text-sm text-danger">
          We could not add that to your plan. Try again.
        </p>
      ) : null}
      {pages > 1 ? (
        <Button type="button" variant="outline" onClick={props.onNextPage}>
          Show other picks
        </Button>
      ) : null}
    </>
  );
}
