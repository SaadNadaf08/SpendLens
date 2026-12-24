insert into categories(id,name) values
    (1, 'Food & Dining'),
    (2, 'Groceries'),
    (3, 'Transport'),
    (4, 'Shopping'),
    (5, 'Bills & Utilities'),
    (6, 'Subscriptions'),
    (7, 'Rent'),
    (8, 'Health'),
    (9, 'Education'),
    (10, 'Entertainment'),
    (11, 'Travel'),
    (12, 'Cash Withdrawal'),
    (13, 'Transfers'),
    (14, 'Salary & Income'),
    (15, 'Investments'),
    (16, 'Fees & Charges'),
    (17, 'Uncategorized');
alter table transactions alter column category_id set default 17;
update transactions set category_id=17 where category_id is null;
alter table transactions alter column category_id set not null;
