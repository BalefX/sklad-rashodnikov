-- Version 5: use a new RPC name so PostgREST cannot route calls to an older intake function.
-- Safe to run more than once in Supabase SQL Editor.

create or replace function public.add_stock_product_v5(
 p_name text,
 p_model text default '',
 p_manufacturer text default '',
 p_article text default '',
 p_barcode text default '',
 p_description text default '',
 p_box_name text default 'Короб 1'
) returns jsonb
language plpgsql
security definer
set search_path = public
as $func$
declare
 v_product_id bigint;
 v_box_id bigint;
 v_barcode text := nullif(trim(coalesce(p_barcode,'')), '');
 v_created boolean := false;
begin
 if length(trim(coalesce(p_name,'')))=0 then
   raise exception 'Не указано название';
 end if;

 -- Exact barcode only. Never merge by article, title, description or OCR text.
 if v_barcode is not null then
   select id into v_product_id
   from public.products
   where barcode = v_barcode
   order by id
   limit 1
   for update;
 end if;

 if v_product_id is not null then
   perform public.move_stock(v_product_id, p_box_name, 1, 'Приход');
 else
   insert into public.products(name,model,manufacturer,article,barcode,description,label_photo_path,product_photo_path)
   values(
     trim(p_name), coalesce(p_model,''), coalesce(p_manufacturer,''),
     trim(coalesce(p_article,'')), coalesce(v_barcode,''),
     coalesce(p_description,''), '', ''
   )
   returning id into v_product_id;

   insert into public.boxes(product_id,box_name)
   values(v_product_id, coalesce(nullif(trim(p_box_name),''),'Без короба'))
   returning id into v_box_id;

   insert into public.stock_balances(box_id,quantity) values(v_box_id,1);
   insert into public.stock_movements(product_id,box_id,operation,quantity)
   values(v_product_id,v_box_id,'Приход',1);
   v_created := true;
 end if;

 return jsonb_build_object('product_id',v_product_id,'created',v_created);
end
$func$;

revoke all on function public.add_stock_product_v5(text,text,text,text,text,text,text) from public;
grant execute on function public.add_stock_product_v5(text,text,text,text,text,text,text) to anon, authenticated;
notify pgrst, 'reload schema';
