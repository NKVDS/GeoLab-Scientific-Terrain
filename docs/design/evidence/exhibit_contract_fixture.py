"""Finite arithmetic counterexample/selection fixture, NOT the terrain planner.

Run with Python 3. No packages, files, Minecraft objects, seed distribution,
geological model, pathfinding, or production-solver claims are involved.
"""

from itertools import combinations, product
from math import comb

PLAN_IDS = tuple(range(15))
ELIGIBLE = {0, 1, 3, 4, 5, 7, 8, 10, 12, 14}
FAMILY = {i: i % 4 for i in ELIGIBLE}
WINDOWS = (
    {0, 1, 2, 3, 4, 5, 6},
    {4, 5, 6, 7, 8, 9, 10},
    {8, 9, 10, 11, 12, 13, 14},
)
CONFLICTS = ({0, 1}, {4, 5}, {7, 8}, {12, 14})


def validate_partition(groups, expected):
    seen = set()
    for group in groups:
        if not group or len(group) != len(set(group)) or seen.intersection(group):
            return False
        seen.update(group)
    return seen == set(expected)


def compose(signatures, target_special, resource_budget):
    """Count/resource DP for independent synthetic signatures only.

    A signature is (id, final_special_count, reserved_resource). Real spatial
    coupling and boundary compatibility are deliberately NOT modeled here.
    """
    states = {(0, 0): ()}
    for component in signatures:
        updated = {}
        for (count, resource), chosen in sorted(states.items()):
            for signature_id, extra_count, extra_resource in sorted(component):
                key = (count + extra_count, resource + extra_resource)
                if key[0] > target_special or key[1] > resource_budget:
                    continue
                path = chosen + (signature_id,)
                if key not in updated or path < updated[key]:
                    updated[key] = path
        states = updated
    results = [(resource, path) for (count, resource), path in states.items()
               if count == target_special]
    return min(results) if results else None


def solve(candidates, resource_budget=11):
    """Exhaustive reference for this 15-plan toy only, not a scalable algorithm."""
    feasible = []
    for choice in combinations(sorted(candidates), 6):
        chosen = set(choice)
        if any(pair <= chosen for pair in CONFLICTS):
            continue
        if sum(1 + (i % 3 == 0) for i in chosen) > resource_budget:
            continue
        if any(len(chosen & w) < 2 or len(w - chosen) < 2 for w in WINDOWS):
            continue
        coverage = [len({FAMILY[i] for i in chosen & w}) for w in WINDOWS]
        if min(coverage) < 2:
            continue
        objective = (-min(coverage), -sum(coverage), choice)
        feasible.append((objective, choice, coverage))
    return min(feasible) if feasible else None, len(feasible)


def main():
    best, count = solve(ELIGIBLE)
    reverse, reverse_count = solve(reversed(sorted(ELIGIBLE)))
    assert best is not None
    assert (best, count) == (reverse, reverse_count)
    assert len(best[1]) == 6 and len(PLAN_IDS) - len(best[1]) == 9
    assert solve(sorted(ELIGIBLE)[:5])[0] is None
    assert solve(ELIGIBLE, resource_budget=5)[0] is None

    sequences = 0
    for seq in product((0, 1), repeat=15):
        if all(sum(seq[i:i + 5]) == 2 for i in range(11)):
            assert all(seq[i] == seq[i + 5] for i in range(10))
            sequences += 1
    assert sequences == comb(5, 2) == 10

    # A range of counts is not a certificate that intermediate counts exist.
    left_counts = {0, 2}
    right_counts = {0, 2}
    attainable = {a + b for a in left_counts for b in right_counts}
    assert min(attainable) <= 3 <= max(attainable)
    assert 3 not in attainable

    # Independent boundary promises may each be true but not jointly fundable.
    requests = (7, 7)
    shared_supply = 10
    assert all(request <= shared_supply for request in requests)
    assert sum(requests) > shared_supply

    assert validate_partition((tuple(range(5)), tuple(range(5, 15))), PLAN_IDS)
    assert not validate_partition((tuple(range(10)), tuple(range(5, 15))), PLAN_IDS)
    assert not validate_partition(((), PLAN_IDS), PLAN_IDS)

    # Independent synthetic components own 4, 6 and 5 plans (not spatial tiles).
    signatures = (
        (('A0', 0, 0), ('A2', 2, 3)),
        (('B0', 0, 0), ('B1', 1, 2), ('B3', 3, 4)),
        (('C0', 0, 0), ('C1', 1, 2), ('C2', 2, 3)),
    )
    composed = compose(signatures, 6, 9)
    assert composed == (9, ('A2', 'B3', 'C1'))
    assert compose(tuple(tuple(reversed(c)) for c in signatures), 6, 9) == composed
    # An observed candidate losing its special witness cannot retain its old label.
    changed = signatures[:2] + ((('C0', 0, 0), ('C1', 0, 2), ('C2', 2, 3)),)
    assert compose(changed, 6, 9) is None
    assert compose(((('X0', 0, 0), ('X3', 3, 1)),), 2, 9) is None

    # Equal scalar totals do not certify separate accounting owners.
    per_owner_target = (2, 2)
    wrong_owner_distribution = (3, 1)
    assert sum(per_owner_target) == sum(wrong_owner_distribution)
    assert per_owner_target != wrong_owner_distribution
    # A failed context must not invalidate the same candidate in another one.
    banned_contexts = {('candidate_C', 'context_B')}
    assert ('candidate_C', 'context_A') not in banned_contexts
    assert ('candidate_C', 'context_B') in banned_contexts

    print('ABSTRACT_FIXTURE_ONLY NOT_TERRAIN_NOT_MINECRAFT')
    print('aggregate_candidates', comb(15, 6), 'eligible_candidates',
          comb(len(ELIGIBLE), 6), 'feasible', count)
    print('selected_special', best[1], 'normal', len(PLAN_IDS) - len(best[1]),
          'special', len(best[1]), 'window_family_counts', best[2])
    print('reverse_enumeration_same=True insufficient_eligible_rejected=True '
          'insufficient_resource_rejected=True')
    print('every_five_exact_two_forces_period_5_valid_sequences', sequences)
    print('capacity_interval_is_not_attainable_set', sorted(attainable),
          'quota_3_rejected=True')
    print('separately_feasible_shared_requests', requests,
          'supply', shared_supply, 'joint_request_rejected=True')
    print('partition_overlap_and_empty_rejected=True')
    print('independent_signature_dp', composed,
          'changed_outcome_invalidates_quota=True')
    print('per_owner_vectors_not_scalar_totals=True context_specific_bans=True')


if __name__ == '__main__':
    main()
