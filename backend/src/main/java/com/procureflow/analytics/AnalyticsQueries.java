package com.procureflow.analytics;

/** Reporting SQL, kept together. All values are bound parameters. */
public final class AnalyticsQueries {
    private AnalyticsQueries() {}

    static final String COMMITTED = "('APPROVED','SENT_TO_SUPPLIER','PARTIALLY_DELIVERED','COMPLETED')";

    static final String OVERVIEW = """
            select
              (select count(*) from suppliers) as total_suppliers,
              (select count(*) from purchase_orders) as total_purchase_orders,
              (select coalesce(sum(total_amount),0) from purchase_orders where status in %s) as total_spend,
              (select count(*) from approvals where status = 'PENDING') as pending_approvals,
              (select count(*) from invoices) as total_invoices,
              (select count(*) from rfqs where status = 'PUBLISHED' and deadline > now()) as active_rfqs,
              (select count(*) from rfq_invitations i join rfqs r on r.id = i.rfq_id
                 where r.status = 'PUBLISHED' and r.deadline > now()
                   and not exists (select 1 from quotations q where q.rfq_id = i.rfq_id and q.supplier_id = i.supplier_id)
              ) as pending_quotations,
              (select coalesce(round(100.0 * count(q.id) / nullif(count(i.id),0), 1), 0) from rfq_invitations i
                 left join quotations q on q.rfq_id = i.rfq_id and q.supplier_id = i.supplier_id
              ) as supplier_participation_pct,
              (select count(*) from invoices where status in ('PENDING_REVIEW','VALIDATED')) as pending_invoices,
              (select count(*) from invoices where status = 'APPROVED') as approved_invoices,
              (select count(*) from invoices where status = 'REJECTED') as rejected_invoices,
              (select count(*) from invoices where status = 'FLAGGED') as invoice_discrepancies
            """.formatted(COMMITTED);

    static final String PO_BY_STATUS =
            "select status, count(*) as count, coalesce(sum(total_amount),0) as amount from purchase_orders group by status order by status";

    static final String SPENDING = """
            with months as (
              select date_trunc('month', now()) - make_interval(months => g) as m
              from generate_series(0, ? - 1) as g
            )
            select to_char(m, 'YYYY-MM') as month,
              (select coalesce(sum(p.total_amount),0) from purchase_orders p
                 where p.status in %s and date_trunc('month', p.created_at) = m) as committed,
              (select coalesce(sum(i.total_amount),0) from invoices i
                 where i.status = 'APPROVED' and date_trunc('month', i.reviewed_at) = m) as invoiced
            from months order by m
            """.formatted(COMMITTED);

    static final String SUPPLIER_PERFORMANCE = """
            select s.id as supplier_id, s.company_name, s.rating, s.quality_score, s.rating_count,
              count(p.id) filter (where p.status in %s) as orders,
              count(p.id) filter (where p.status = 'COMPLETED') as completed,
              round(avg(case when p.completed_at is null or p.expected_delivery_date is null then null
                             when p.completed_at::date <= p.expected_delivery_date then 100.0 else 0 end), 1) as on_time_pct,
              coalesce(sum(p.total_amount) filter (where p.status in %s), 0) as spend
            from suppliers s left join purchase_orders p on p.supplier_id = s.id
            where s.status = 'APPROVED'
            group by s.id order by spend desc, s.id limit 20
            """.formatted(COMMITTED, COMMITTED);

    /** Facts per supplier that has quoted a matching item. */
    static final String RECOMMENDATION = """
            with price as (
              select q.supplier_id, avg(qi.unit_price) as avg_price
              from quotation_items qi
              join quotations q on q.id = qi.quotation_id
              join rfq_items ri on ri.id = qi.rfq_item_id
              join rfqs r on r.id = q.rfq_id
              where lower(ri.item_name) like ?
                and (r.status in ('CLOSED','AWARDED') or r.deadline < now())
              group by q.supplier_id
            )
            select s.id, s.company_name, price.avg_price,
              case when s.rating_count > 0 then s.quality_score end as quality,
              case when s.rating_count > 0 then s.rating end as rating,
              (select avg(case when p.completed_at::date <= p.expected_delivery_date then 1.0 else 0 end)
                 from purchase_orders p where p.supplier_id = s.id and p.status = 'COMPLETED') as on_time,
              (select avg(case when i.status = 'APPROVED' then 1.0 else 0 end)
                 from invoices i where i.supplier_id = s.id and i.status in ('APPROVED','REJECTED')) as reliability
            from price join suppliers s on s.id = price.supplier_id
            where s.status = 'APPROVED'
            """;

    static final String MISMATCHED_INVOICES = """
            select i.invoice_number, s.company_name, i.po_number, i.total_amount, i.status,
                   string_agg(a.anomaly_type || ': ' || a.explanation, ' | ') as findings
            from invoices i join suppliers s on s.id = i.supplier_id
            join invoice_anomalies a on a.invoice_id = i.id
            where a.anomaly_type in ('PO_NOT_FOUND','PO_NOT_PAYABLE','SUPPLIER_MISMATCH','AMOUNT_EXCEEDS_PO',
                                     'TAX_MISMATCH','LINE_ITEM_MISMATCH') and i.status <> 'REJECTED'
            group by i.id, s.company_name order by i.id desc limit 20
            """;

    static final String PENDING_ORDERS = """
            select p.po_number, s.company_name, p.status, p.total_amount, p.expected_delivery_date
            from purchase_orders p join suppliers s on s.id = p.supplier_id
            where p.status in ('DRAFT','PENDING_APPROVAL','APPROVED','SENT_TO_SUPPLIER','PARTIALLY_DELIVERED')
            order by p.id desc limit 20
            """;

    static final String INVOICE_FLAGS = """
            select i.invoice_number, s.company_name, i.status, a.anomaly_type, a.severity, a.explanation,
                   a.recommended_action
            from invoices i join suppliers s on s.id = i.supplier_id
            left join invoice_anomalies a on a.invoice_id = i.id
            where i.normalized_number = ? order by i.id desc limit 20
            """;
}
