-- Keep the sum and the balance calculation numeric until the final bigint assignment.
CREATE OR REPLACE FUNCTION ledger.record_journal_transaction(
    p_journal_transaction_id uuid,
    p_monetary_operation_id uuid,
    p_stage text,
    p_ledger_account_ids uuid[],
    p_currency_codes varchar(3)[],
    p_posting_directions text[],
    p_posting_amounts_minor bigint[]
) RETURNS uuid
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, ledger, pg_temp
AS $$
DECLARE
    v_count integer;
    v_idx integer;
    v_distinct_accounts uuid[];
    v_account_id uuid;
    v_balance_delta_minor numeric;
    v_unbalanced_currency text;
BEGIN
    IF p_journal_transaction_id IS NULL OR p_monetary_operation_id IS NULL OR p_stage IS NULL THEN
        RAISE EXCEPTION 'journal_transaction_id, monetary_operation_id, and stage must not be null'
            USING ERRCODE = '22004';
    END IF;

    IF p_ledger_account_ids IS NULL OR p_currency_codes IS NULL
        OR p_posting_directions IS NULL OR p_posting_amounts_minor IS NULL THEN
        RAISE EXCEPTION 'posting arrays must not be null'
            USING ERRCODE = '22004';
    END IF;

    IF array_ndims(p_ledger_account_ids) IS DISTINCT FROM 1
        OR array_ndims(p_currency_codes) IS DISTINCT FROM 1
        OR array_ndims(p_posting_directions) IS DISTINCT FROM 1
        OR array_ndims(p_posting_amounts_minor) IS DISTINCT FROM 1 THEN
        RAISE EXCEPTION 'posting arrays must be one-dimensional'
            USING ERRCODE = '22023';
    END IF;

    v_count := COALESCE(array_length(p_ledger_account_ids, 1), 0);
    IF v_count < 2
        OR v_count > 32767
        OR array_lower(p_ledger_account_ids, 1) <> 1
        OR array_lower(p_currency_codes, 1) <> 1
        OR array_lower(p_posting_directions, 1) <> 1
        OR array_lower(p_posting_amounts_minor, 1) <> 1
        OR array_length(p_currency_codes, 1) <> v_count
        OR array_length(p_posting_directions, 1) <> v_count
        OR array_length(p_posting_amounts_minor, 1) <> v_count THEN
        RAISE EXCEPTION 'posting arrays must be 1-based, equal length, and contain between 2 and 32767 entries'
            USING ERRCODE = '22023';
    END IF;

    FOR v_idx IN 1..v_count LOOP
        IF p_ledger_account_ids[v_idx] IS NULL
            OR p_currency_codes[v_idx] IS NULL
            OR p_posting_directions[v_idx] IS NULL
            OR p_posting_amounts_minor[v_idx] IS NULL THEN
            RAISE EXCEPTION 'posting line % contains null value', v_idx
                USING ERRCODE = '22004';
        END IF;
        IF p_posting_directions[v_idx] NOT IN ('DEBIT', 'CREDIT') THEN
            RAISE EXCEPTION 'invalid posting_direction at line %: %', v_idx, p_posting_directions[v_idx]
                USING ERRCODE = '22023';
        END IF;
        IF p_posting_amounts_minor[v_idx] <= 0 THEN
            RAISE EXCEPTION 'posting_amount_minor must be positive at line %', v_idx
                USING ERRCODE = '22023';
        END IF;
    END LOOP;

    SELECT currency_code
      INTO v_unbalanced_currency
      FROM unnest(p_currency_codes, p_posting_directions, p_posting_amounts_minor)
           AS entry(currency_code, direction, amount_minor)
     GROUP BY currency_code
    HAVING SUM(CASE WHEN direction = 'DEBIT' THEN amount_minor ELSE 0 END)
           <> SUM(CASE WHEN direction = 'CREDIT' THEN amount_minor ELSE 0 END)
        OR COUNT(*) FILTER (WHERE direction = 'DEBIT') = 0
        OR COUNT(*) FILTER (WHERE direction = 'CREDIT') = 0
     LIMIT 1;

    IF v_unbalanced_currency IS NOT NULL THEN
        RAISE EXCEPTION 'journal postings are unbalanced or missing debit/credit side for currency %', v_unbalanced_currency
            USING ERRCODE = '23514';
    END IF;

    -- Lock affected balance rows strictly one-by-one in ascending UUID order to prevent deadlocks
    SELECT ARRAY(
        SELECT DISTINCT account_id
          FROM unnest(p_ledger_account_ids) AS account_id
         ORDER BY account_id
    ) INTO v_distinct_accounts;

    FOREACH v_account_id IN ARRAY v_distinct_accounts LOOP
        PERFORM 1
           FROM ledger.ledger_account_balance bal
          WHERE bal.ledger_account_id = v_account_id
            FOR UPDATE;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'ledger account % does not exist in ledger_account_balance', v_account_id
                USING ERRCODE = '23503';
        END IF;
    END LOOP;

    INSERT INTO ledger.journal_transaction (id, monetary_operation_id, stage)
    VALUES (p_journal_transaction_id, p_monetary_operation_id, p_stage);

    INSERT INTO ledger.ledger_posting (
        journal_transaction_id,
        line_no,
        ledger_account_id,
        currency_code,
        posting_direction,
        posting_amount_minor
    )
    SELECT p_journal_transaction_id,
           ordinality::smallint,
           account_id,
           currency_code,
           direction,
           amount_minor
      FROM unnest(
               p_ledger_account_ids,
               p_currency_codes,
               p_posting_directions,
               p_posting_amounts_minor
           ) WITH ORDINALITY AS entry(account_id, currency_code, direction, amount_minor);

    FOR v_account_id, v_balance_delta_minor IN
        SELECT account_id,
               SUM(CASE WHEN direction = 'CREDIT' THEN amount_minor ELSE -amount_minor END) AS balance_delta_minor
          FROM unnest(p_ledger_account_ids, p_posting_directions, p_posting_amounts_minor)
               AS entry(account_id, direction, amount_minor)
         GROUP BY account_id
         ORDER BY account_id
    LOOP
        UPDATE ledger.ledger_account_balance
           SET balance_minor = (balance_minor + v_balance_delta_minor)::bigint
         WHERE ledger_account_id = v_account_id;
    END LOOP;

    RETURN p_journal_transaction_id;
END;
$$;
